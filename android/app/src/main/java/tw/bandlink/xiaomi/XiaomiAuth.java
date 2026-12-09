// Ported from Gadgetbridge (AGPL-3.0):
//   app/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/xiaomi/XiaomiAuthService.java
// Upstream commit e5507037086e5dd7388a47f731f8ed80f03a1823 (2026-11-29).
// Changes: no GBDevice/prefs (key passed in), plain BouncyCastle instead of the shaded copy,
// no commons-lang3, handshake returns commands instead of sending them.
// Upstream copyright:
//   Copyright (C) 2023-2024 Andreas Shimokawa, José Rebelo, Yoran Vulker
//   Part of Gadgetbridge, licensed under the GNU AGPL v3 or later (see LICENSE).
package tw.bandlink.xiaomi;

import com.google.protobuf.ByteString;

import org.bouncycastle.crypto.InvalidCipherTextException;
import org.bouncycastle.crypto.engines.AESEngine;
import org.bouncycastle.crypto.modes.CCMBlockCipher;
import org.bouncycastle.crypto.modes.CCMModeCipher;
import org.bouncycastle.crypto.params.AEADParameters;
import org.bouncycastle.crypto.params.KeyParameter;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import tw.bandlink.proto.xiaomi.Account;
import tw.bandlink.proto.xiaomi.Auth;
import tw.bandlink.proto.xiaomi.CompanionDevice;
import tw.bandlink.proto.xiaomi.XiaomiProto;

/**
 * Xiaomi "miwear-auth" handshake and session crypto.
 *
 * <pre>
 * phone -> band  type 1 / subtype 26  AppVerify{phone nonce}
 * band  -> phone type 1 / subtype 26  DeviceVerify{watch nonce, hmac}
 * phone -> band  type 1 / subtype 27  AppConfirm{hmac, AES-CCM(device info)}
 * band  -> phone type 1 / subtype 27  success
 * </pre>
 */
public final class XiaomiAuth {
    public static final int COMMAND_TYPE = 1;
    public static final int CMD_NONCE = 26;
    public static final int CMD_AUTH = 27;

    private final byte[] secretKey;
    private final byte[] phoneNonce = new byte[16];
    private final byte[] encryptionKey = new byte[16];
    private final byte[] decryptionKey = new byte[16];
    private final byte[] encryptionNonce = new byte[4];
    private final byte[] decryptionNonce = new byte[4];
    private volatile boolean encryptionInitialized = false;

    /** @param authKey the 16-byte key extracted from the Mi Fitness logs */
    public XiaomiAuth(final byte[] authKey) {
        if (authKey == null || authKey.length != 16) {
            throw new IllegalArgumentException("auth key must be 16 bytes (32 hex digits)");
        }
        this.secretKey = authKey.clone();
    }

    public boolean isEncryptionInitialized() {
        return encryptionInitialized;
    }

    /** Step 1: a fresh random phone nonce, wrapped in the command to send. */
    public XiaomiProto.Command startHandshake() {
        encryptionInitialized = false;
        new SecureRandom().nextBytes(phoneNonce);
        return buildNonceCommand(phoneNonce);
    }

    static XiaomiProto.Command buildNonceCommand(final byte[] nonce) {
        return XiaomiProto.Command.newBuilder()
                .setType(COMMAND_TYPE)
                .setSubtype(CMD_NONCE)
                .setAuth(Account.newBuilder()
                        .setAppVerify(Auth.AppVerify.newBuilder().setNonce(ByteString.copyFrom(nonce))))
                .build();
    }

    /**
     * Step 2: derive the session keys from the band's nonce and verify its HMAC.
     *
     * @return the confirmation command to send, or null if the band's HMAC does not match
     *         (wrong auth key)
     */
    public XiaomiProto.Command handleWatchNonce(final Auth.DeviceVerify deviceVerify,
                                                final int phoneApiLevel,
                                                final String phoneModel,
                                                final String region) {
        final byte[] watchNonce = deviceVerify.getNonce().toByteArray();
        final byte[] derived = computeAuthStep3Hmac(secretKey, phoneNonce, watchNonce);

        System.arraycopy(derived, 0, decryptionKey, 0, 16);
        System.arraycopy(derived, 16, encryptionKey, 0, 16);
        System.arraycopy(derived, 32, decryptionNonce, 0, 4);
        System.arraycopy(derived, 36, encryptionNonce, 0, 4);

        final byte[] expected = hmacSha256(decryptionKey, Hex.concat(watchNonce, phoneNonce));
        if (!Arrays.equals(expected, deviceVerify.getHmac().toByteArray())) {
            return null;
        }

        final CompanionDevice deviceInfo = CompanionDevice.newBuilder()
                .setUnknown1(0)
                .setPhoneApiLevel(phoneApiLevel)
                .setPhoneName(phoneModel)
                .setUnknown3(224)
                .setRegion(region)
                .build();

        final byte[] encryptedNonces = hmacSha256(encryptionKey, Hex.concat(phoneNonce, watchNonce));
        final byte[] encryptedDeviceInfo = encrypt(deviceInfo.toByteArray(), 0);

        return XiaomiProto.Command.newBuilder()
                .setType(COMMAND_TYPE)
                .setSubtype(CMD_AUTH)
                .setAuth(Account.newBuilder().setAppConfirm(Auth.AppConfirm.newBuilder()
                        .setEncryptedNonces(ByteString.copyFrom(encryptedNonces))
                        .setEncryptedDeviceInfo(ByteString.copyFrom(encryptedDeviceInfo))))
                .build();
    }

    /** Step 3: the band accepted us; further traffic is encrypted. */
    public void onAuthSuccess() {
        encryptionInitialized = true;
    }

    // ---- SPP V1 crypto: AES-CCM, 4-byte MAC ----

    public byte[] encrypt(final byte[] payload, final int counter) {
        final byte[] nonce = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
                .put(encryptionNonce).putInt(0).putInt(counter).array();
        return ccm(true, encryptionKey, nonce, payload, 32);
    }

    public byte[] decrypt(final byte[] payload) {
        final byte[] nonce = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
                .put(decryptionNonce).putInt(0).putInt(0).array();
        return ccm(false, decryptionKey, nonce, payload, 32);
    }

    // ---- SPP V2 crypto: AES-CTR with IV = key (yes, really) ----

    public byte[] encryptV2(final byte[] message) {
        return ctr(Cipher.ENCRYPT_MODE, encryptionKey, message);
    }

    public byte[] decryptV2(final byte[] message) {
        return ctr(Cipher.DECRYPT_MODE, decryptionKey, message);
    }

    // ---- primitives ----

    /** HKDF-like expansion: HMAC-SHA256 keyed with HMAC(phoneNonce||watchNonce, secretKey). */
    static byte[] computeAuthStep3Hmac(final byte[] secretKey, final byte[] phoneNonce, final byte[] watchNonce) {
        final byte[] info = "miwear-auth".getBytes(StandardCharsets.US_ASCII);
        try {
            final Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(Hex.concat(phoneNonce, watchNonce), "HmacSHA256"));
            final byte[] prk = mac.doFinal(secretKey);
            mac.init(new SecretKeySpec(prk, "HmacSHA256"));

            final byte[] output = new byte[64];
            byte[] tmp = new byte[0];
            int i = 0;
            for (byte b = 1; i < output.length; b++) {
                mac.update(tmp);
                mac.update(info);
                mac.update(b);
                tmp = mac.doFinal();
                for (int j = 0; j < tmp.length && i < output.length; j++, i++) {
                    output[i] = tmp[j];
                }
            }
            return output;
        } catch (final GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }

    static byte[] hmacSha256(final byte[] key, final byte[] input) {
        try {
            final Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(input);
        } catch (final GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }

    static byte[] ccm(final boolean forEncrypt, final byte[] key, final byte[] nonce,
                      final byte[] input, final int macBits) {
        final CCMModeCipher cipher = CCMBlockCipher.newInstance(AESEngine.newInstance());
        cipher.init(forEncrypt, new AEADParameters(new KeyParameter(key), macBits, nonce, null));
        final byte[] out = new byte[cipher.getOutputSize(input.length)];
        final int n = cipher.processBytes(input, 0, input.length, out, 0);
        try {
            cipher.doFinal(out, n);
        } catch (final InvalidCipherTextException e) {
            throw new IllegalStateException("AES-CCM failed (MAC mismatch?)", e);
        }
        return out;
    }

    static byte[] ctr(final int mode, final byte[] key, final byte[] message) {
        try {
            final Cipher cipher = Cipher.getInstance("AES/CTR/NoPadding");
            cipher.init(mode, new SecretKeySpec(key, "AES"), new IvParameterSpec(key));
            return cipher.doFinal(message);
        } catch (final GeneralSecurityException e) {
            throw new IllegalStateException("AES-CTR failed", e);
        }
    }
}

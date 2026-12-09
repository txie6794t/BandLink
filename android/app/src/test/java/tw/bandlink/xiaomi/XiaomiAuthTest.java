package tw.bandlink.xiaomi;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.protobuf.ByteString;

import org.junit.Test;

import java.util.Arrays;

import tw.bandlink.proto.xiaomi.Auth;
import tw.bandlink.proto.xiaomi.CompanionDevice;
import tw.bandlink.proto.xiaomi.XiaomiProto;

/**
 * Simulates the band side of the handshake with the same derivation, so we check that both
 * ends agree on keys and that a wrong key is detected. (No real-device test vectors exist in
 * Gadgetbridge; the first real check is connecting to the band.)
 */
public class XiaomiAuthTest {
    private static final byte[] KEY = Hex.parse("0x00112233445566778899aabbccddeeff");
    private static final byte[] WATCH_NONCE = Hex.parse("0f0e0d0c0b0a09080706050403020100");

    private static Auth.DeviceVerify watchReply(final byte[] bandKey, final byte[] phoneNonce) {
        final byte[] derived = XiaomiAuth.computeAuthStep3Hmac(bandKey, phoneNonce, WATCH_NONCE);
        // The band encrypts with what the phone calls its decryption key (bytes 0..16).
        final byte[] bandEncKey = Arrays.copyOfRange(derived, 0, 16);
        final byte[] hmac = XiaomiAuth.hmacSha256(bandEncKey, Hex.concat(WATCH_NONCE, phoneNonce));
        return Auth.DeviceVerify.newBuilder()
                .setNonce(ByteString.copyFrom(WATCH_NONCE))
                .setHmac(ByteString.copyFrom(hmac))
                .build();
    }

    @Test
    public void derivationIsDeterministicAnd64Bytes() {
        final byte[] phoneNonce = new byte[16];
        final byte[] a = XiaomiAuth.computeAuthStep3Hmac(KEY, phoneNonce, WATCH_NONCE);
        final byte[] b = XiaomiAuth.computeAuthStep3Hmac(KEY, phoneNonce, WATCH_NONCE);
        assertEquals(64, a.length);
        assertArrayEquals(a, b);
    }

    @Test
    public void handshakeSucceedsWithMatchingKey() throws Exception {
        final XiaomiAuth auth = new XiaomiAuth(KEY);
        final XiaomiProto.Command step1 = auth.startHandshake();
        assertEquals(XiaomiAuth.COMMAND_TYPE, step1.getType());
        assertEquals(XiaomiAuth.CMD_NONCE, step1.getSubtype());
        final byte[] phoneNonce = step1.getAuth().getAppVerify().getNonce().toByteArray();
        assertEquals(16, phoneNonce.length);

        final XiaomiProto.Command step2 = auth.handleWatchNonce(watchReply(KEY, phoneNonce), 34, "SM-TEST", "ZH");
        assertNotNull(step2);
        assertEquals(XiaomiAuth.CMD_AUTH, step2.getSubtype());

        // Band side: check the confirmation HMAC and decrypt the device info.
        final byte[] derived = XiaomiAuth.computeAuthStep3Hmac(KEY, phoneNonce, WATCH_NONCE);
        final byte[] phoneEncKey = Arrays.copyOfRange(derived, 16, 32);
        final byte[] phoneEncNonce = Arrays.copyOfRange(derived, 36, 40);
        assertArrayEquals(
                XiaomiAuth.hmacSha256(phoneEncKey, Hex.concat(phoneNonce, WATCH_NONCE)),
                step2.getAuth().getAppConfirm().getEncryptedNonces().toByteArray());

        final byte[] ccmNonce = new byte[12];
        System.arraycopy(phoneEncNonce, 0, ccmNonce, 0, 4);
        final byte[] plain = XiaomiAuth.ccm(false, phoneEncKey, ccmNonce,
                step2.getAuth().getAppConfirm().getEncryptedDeviceInfo().toByteArray(), 32);
        final CompanionDevice info = CompanionDevice.parseFrom(plain);
        assertEquals("SM-TEST", info.getPhoneName());
        assertEquals("ZH", info.getRegion());
        assertEquals(224, info.getUnknown3());
    }

    @Test
    public void wrongKeyIsDetected() {
        final XiaomiAuth auth = new XiaomiAuth(KEY);
        final byte[] phoneNonce = auth.startHandshake().getAuth().getAppVerify().getNonce().toByteArray();
        final byte[] otherKey = Hex.parse("ffeeddccbbaa99887766554433221100");
        assertNull(auth.handleWatchNonce(watchReply(otherKey, phoneNonce), 34, "SM-TEST", "ZH"));
    }

    @Test
    public void v2CtrIsSymmetricBetweenPhoneAndBand() {
        final XiaomiAuth auth = new XiaomiAuth(KEY);
        final byte[] phoneNonce = auth.startHandshake().getAuth().getAppVerify().getNonce().toByteArray();
        assertNotNull(auth.handleWatchNonce(watchReply(KEY, phoneNonce), 34, "SM-TEST", "ZH"));
        auth.onAuthSuccess();
        assertTrue(auth.isEncryptionInitialized());

        final byte[] derived = XiaomiAuth.computeAuthStep3Hmac(KEY, phoneNonce, WATCH_NONCE);
        final byte[] bandEncKey = Arrays.copyOfRange(derived, 0, 16);   // = phone decryption key
        final byte[] phoneEncKey = Arrays.copyOfRange(derived, 16, 32); // = band decryption key

        final byte[] msg = "battery please".getBytes();
        final byte[] fromPhone = auth.encryptV2(msg);
        assertFalse(Arrays.equals(msg, fromPhone));
        assertArrayEquals(msg, XiaomiAuth.ctr(javax.crypto.Cipher.DECRYPT_MODE, phoneEncKey, fromPhone));

        final byte[] fromBand = XiaomiAuth.ctr(javax.crypto.Cipher.ENCRYPT_MODE, bandEncKey, msg);
        assertArrayEquals(msg, auth.decryptV2(fromBand));
    }

    @Test
    public void hexParseAcceptsPrefixAndRejectsGarbage() {
        assertEquals(16, Hex.parse(" 0x00112233445566778899AABBCCDDEEFF ").length);
        try {
            Hex.parse("0x12z4");
            throw new AssertionError("expected failure");
        } catch (final IllegalArgumentException expected) {
            // ok
        }
    }
}

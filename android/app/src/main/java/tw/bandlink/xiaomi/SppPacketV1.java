// Ported from Gadgetbridge (AGPL-3.0):
//   app/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/xiaomi/XiaomiSppPacketV1.java
// Upstream commit e5507037086e5dd7388a47f731f8ed80f03a1823 (2026-11-29).
// Changes: trimmed to what this app needs, no logging framework.
// Upstream copyright:
//   Copyright (C) 2023-2024 Yoran Vulker
//   Part of Gadgetbridge, licensed under the GNU AGPL v3 or later (see LICENSE).
package tw.bandlink.xiaomi;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * SPP protocol V1 frame:
 * <pre>
 * ba dc fe | channel | flags | size(le16, = payload + 3) | opcode | serial | dataType | payload | ef
 * </pre>
 * Used to ask for the protocol version, and for everything on bands that only speak V1.
 */
public final class SppPacketV1 {
    public static final byte[] PREAMBLE = {(byte) 0xba, (byte) 0xdc, (byte) 0xfe};
    public static final byte EPILOGUE = (byte) 0xef;
    /** Header (7) + epilogue (1); the size field additionally counts opcode/serial/dataType. */
    public static final int MIN_PACKET_SIZE = 11;

    public static final int CHANNEL_VERSION = 0;
    public static final int CHANNEL_PROTO_RX = 1;
    public static final int CHANNEL_PROTO_TX = 2;
    public static final int CHANNEL_FITNESS = 3;
    public static final int CHANNEL_MASS = 5;

    public static final int DATA_TYPE_PLAIN = 0;
    public static final int DATA_TYPE_ENCRYPTED = 1;
    public static final int DATA_TYPE_AUTH = 2;

    public static final int OPCODE_READ = 0;
    public static final int OPCODE_SEND = 2;

    public final Channel channel;
    public final boolean needsResponse;
    public final int opCode;
    public final int frameSerial;
    public final int dataType;
    public final byte[] payload;

    public SppPacketV1(final Channel channel, final boolean needsResponse, final int opCode,
                       final int frameSerial, final int dataType, final byte[] payload) {
        this.channel = channel;
        this.needsResponse = needsResponse;
        this.opCode = opCode;
        this.frameSerial = frameSerial;
        this.dataType = dataType;
        this.payload = payload;
    }

    public static int dataTypeForChannel(final Channel channel) {
        switch (channel) {
            case Authentication:
                return DATA_TYPE_AUTH;
            case ProtobufCommand:
            case Version:
            case Data:
                return DATA_TYPE_ENCRYPTED;
            default:
                return DATA_TYPE_PLAIN;
        }
    }

    static int rawChannelTx(final Channel channel) {
        switch (channel) {
            case Version:
                return CHANNEL_VERSION;
            case Authentication:
            case ProtobufCommand:
                return CHANNEL_PROTO_TX;
            case Activity:
                return CHANNEL_FITNESS;
            case Data:
                return CHANNEL_MASS;
            default:
                return -1;
        }
    }

    static Channel channelFromRaw(final int raw) {
        switch (raw & 0xff) {
            case CHANNEL_PROTO_RX:
            case CHANNEL_PROTO_TX:
                return Channel.ProtobufCommand;
            case CHANNEL_FITNESS:
                return Channel.Activity;
            case CHANNEL_MASS:
                return Channel.Data;
            case CHANNEL_VERSION:
                return Channel.Version;
            default:
                return Channel.Unknown;
        }
    }

    /** The "what protocol version do you speak?" request, always plaintext. */
    public static byte[] versionRequest() {
        return new SppPacketV1(Channel.Version, true, OPCODE_READ, 0, DATA_TYPE_PLAIN, new byte[0])
                .encode(null, 0);
    }

    /**
     * @param auth            needed only for encrypted payloads
     * @param encryptCounter  per-packet counter for encrypted protobuf payloads (V1 only)
     */
    public byte[] encode(final XiaomiAuth auth, final int encryptCounter) {
        byte[] body = payload;
        if (dataType == DATA_TYPE_ENCRYPTED && channel == Channel.ProtobufCommand) {
            final byte[] enc = auth.encrypt(body, encryptCounter);
            body = ByteBuffer.allocate(enc.length + 2).order(ByteOrder.LITTLE_ENDIAN)
                    .putShort((short) encryptCounter).put(enc).array();
        } else if (dataType == DATA_TYPE_ENCRYPTED && body.length > 0) {
            body = auth.encrypt(body, 0);
        }

        final ByteBuffer buf = ByteBuffer.allocate(MIN_PACKET_SIZE + body.length).order(ByteOrder.LITTLE_ENDIAN);
        buf.put(PREAMBLE);
        buf.put((byte) (rawChannelTx(channel) & 0x0f));
        buf.put((byte) (0x80 | (needsResponse ? 0x40 : 0)));
        buf.putShort((short) (body.length + 3));
        buf.put((byte) opCode);
        buf.put((byte) frameSerial);
        buf.put((byte) dataType);
        buf.put(body);
        buf.put(EPILOGUE);
        return buf.array();
    }

    /**
     * @return total frame length if a complete frame starts at offset 0, 0 if more bytes are
     *         needed, -1 if the bytes at offset 0 are not a V1 frame
     */
    public static int frameLength(final byte[] buf, final int len) {
        if (len < PREAMBLE.length) {
            return 0;
        }
        for (int i = 0; i < PREAMBLE.length; i++) {
            if (buf[i] != PREAMBLE[i]) {
                return -1;
            }
        }
        if (len < 7) {
            return 0;
        }
        final int size = (buf[5] & 0xff) | ((buf[6] & 0xff) << 8);
        final int total = size + 8;
        return len < total ? 0 : total;
    }

    /** @return the decoded frame, or null if malformed */
    public static SppPacketV1 decode(final byte[] frame) {
        if (frame.length < MIN_PACKET_SIZE) {
            return null;
        }
        final ByteBuffer buf = ByteBuffer.wrap(frame).order(ByteOrder.LITTLE_ENDIAN);
        final byte[] pre = new byte[PREAMBLE.length];
        buf.get(pre);
        if (!Arrays.equals(PREAMBLE, pre)) {
            return null;
        }
        final int rawChannel = buf.get() & 0x0f;
        final int flags = buf.get() & 0xff;
        final int payloadLength = (buf.getShort() & 0xffff) - 3;
        if (payloadLength < 0 || payloadLength + MIN_PACKET_SIZE > frame.length) {
            return null;
        }
        final int opCode = buf.get() & 0xff;
        final int serial = buf.get() & 0xff;
        final int dataType = buf.get() & 0xff;
        final byte[] payload = new byte[payloadLength];
        buf.get(payload);
        if (buf.get() != EPILOGUE) {
            return null;
        }
        return new SppPacketV1(channelFromRaw(rawChannel), (flags & 0x40) != 0, opCode, serial, dataType, payload);
    }

    /** Payload after decryption, if the frame is encrypted and the session keys exist. */
    public byte[] decryptedPayload(final XiaomiAuth auth) {
        if (dataType == DATA_TYPE_ENCRYPTED && auth != null && auth.isEncryptionInitialized()) {
            return auth.decrypt(payload);
        }
        return payload;
    }
}

// Ported from Gadgetbridge (AGPL-3.0):
//   app/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/xiaomi/XiaomiSppPacketV2.java
// Upstream commit e5507037086e5dd7388a47f731f8ed80f03a1823 (2026-11-29).
// Changes: flattened the builder class hierarchy into one value class; session config values
// are not parsed (Gadgetbridge ignores them too).
// Upstream copyright:
//   Copyright (C) 2024 Yoran Vulker
//   Part of Gadgetbridge, licensed under the GNU AGPL v3 or later (see LICENSE).
package tw.bandlink.xiaomi;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * SPP protocol V2 frame:
 * <pre>
 * a5 a5 | type(low nibble) | seq | length(le16) | crc16/arc(le16, over payload) | payload
 * </pre>
 * Data payload = rawChannel | opcode | body (body AES-CTR encrypted when opcode = 2).
 */
public final class SppPacketV2 {
    public static final byte[] PREAMBLE = {(byte) 0xa5, (byte) 0xa5};
    public static final int HEADER_SIZE = 8;

    /** Empty payload; seq = next data packet the receiver expects (everything before is acked). */
    public static final int TYPE_NACK = 0;
    public static final int TYPE_ACK = 1;
    public static final int TYPE_SESSION_CONFIG = 2;
    public static final int TYPE_DATA = 3;

    public static final int SESSION_START_REQUEST = 1;
    public static final int SESSION_START_RESPONSE = 2;

    static final int RAW_CHANNEL_PROTOBUF = 1;
    static final int RAW_CHANNEL_DATA = 2;
    static final int RAW_CHANNEL_ACTIVITY = 5;

    public static final int OPCODE_PLAINTEXT = 1;
    public static final int OPCODE_ENCRYPTED = 2;

    public final int type;
    public final int sequenceNumber;
    /** Raw frame payload (for data packets: channel byte + opcode byte + body). */
    public final byte[] payload;

    private SppPacketV2(final int type, final int sequenceNumber, final byte[] payload) {
        this.type = type;
        this.sequenceNumber = sequenceNumber;
        this.payload = payload;
    }

    // ---- encoding ----

    public static byte[] encodeFrame(final int type, final int sequenceNumber, final byte[] payload) {
        final ByteBuffer buf = ByteBuffer.allocate(HEADER_SIZE + payload.length).order(ByteOrder.LITTLE_ENDIAN);
        buf.put(PREAMBLE);
        buf.put((byte) (type & 0x0f));
        buf.put((byte) sequenceNumber);
        buf.putShort((short) payload.length);
        buf.putShort((short) crc16Arc(payload));
        buf.put(payload);
        return buf.array();
    }

    public static byte[] ack(final int sequenceNumber) {
        return encodeFrame(TYPE_ACK, sequenceNumber, new byte[0]);
    }

    /** Session start request, values copied from a packet dump of the official app. */
    public static byte[] sessionStartRequest() {
        return encodeFrame(TYPE_SESSION_CONFIG, 0, new byte[]{
                SESSION_START_REQUEST,
                1, 0x03, 0x00, 0x01, 0x00, 0x00,          // VERSION = 1.0.0
                2, 0x02, 0x00, 0x00, (byte) 0xfc,         // MAX_PACKET_SIZE = 0xfc00
                3, 0x02, 0x00, 0x20, 0x00,                // TX_WIN = 32 frames
                4, 0x02, 0x00, 0x10, 0x27,                // SEND_TIMEOUT = 10000 ms
        });
    }

    static int opCodeForChannel(final Channel channel) {
        switch (channel) {
            case Authentication:
            case Data:
                return OPCODE_PLAINTEXT;
            default:
                return OPCODE_ENCRYPTED;
        }
    }

    static int rawChannel(final Channel channel) {
        switch (channel) {
            case Authentication:
            case ProtobufCommand:
                return RAW_CHANNEL_PROTOBUF;
            case Data:
                return RAW_CHANNEL_DATA;
            case Activity:
                return RAW_CHANNEL_ACTIVITY;
            default:
                return -1;
        }
    }

    /** Data packet payload (not yet framed: the sequence number is assigned at send time). */
    public static byte[] dataPayload(final Channel channel, final byte[] body, final XiaomiAuth auth) {
        final int opCode = opCodeForChannel(channel);
        final byte[] wireBody = opCode == OPCODE_ENCRYPTED ? auth.encryptV2(body) : body;
        final byte[] out = new byte[2 + wireBody.length];
        out[0] = (byte) (rawChannel(channel) & 0x0f);
        out[1] = (byte) opCode;
        System.arraycopy(wireBody, 0, out, 2, wireBody.length);
        return out;
    }

    // ---- decoding ----

    /**
     * @return total frame length if a complete frame starts at offset 0, 0 if more bytes are
     *         needed, -1 if the bytes at offset 0 are not a V2 frame
     */
    public static int frameLength(final byte[] buf, final int len) {
        if (len < 1) {
            return 0;
        }
        if (buf[0] != PREAMBLE[0] || (len >= 2 && buf[1] != PREAMBLE[1])) {
            return -1;
        }
        if (len < HEADER_SIZE) {
            return 0;
        }
        final int total = HEADER_SIZE + ((buf[4] & 0xff) | ((buf[5] & 0xff) << 8));
        return len < total ? 0 : total;
    }

    /** @return the decoded frame, or null if truncated, malformed or the checksum is wrong */
    public static SppPacketV2 decode(final byte[] frame) {
        if (frame.length < HEADER_SIZE || frame[0] != PREAMBLE[0] || frame[1] != PREAMBLE[1]) {
            return null;
        }
        final ByteBuffer buf = ByteBuffer.wrap(frame).order(ByteOrder.LITTLE_ENDIAN);
        buf.position(2);
        final int type = buf.get() & 0x0f;
        final int seq = buf.get() & 0xff;
        final int length = buf.getShort() & 0xffff;
        final int crc = buf.getShort() & 0xffff;
        if (buf.remaining() < length) {
            return null;
        }
        final byte[] payload = new byte[length];
        buf.get(payload);
        if (crc16Arc(payload) != crc) {
            return null;
        }
        return new SppPacketV2(type, seq, payload);
    }

    /** For a data packet: which logical channel it belongs to. */
    public Channel dataChannel() {
        if (payload.length < 2) {
            return Channel.Unknown;
        }
        switch (payload[0] & 0x0f) {
            case RAW_CHANNEL_PROTOBUF:
                return Channel.ProtobufCommand;
            case RAW_CHANNEL_DATA:
                return Channel.Data;
            case RAW_CHANNEL_ACTIVITY:
                return Channel.Activity;
            default:
                return Channel.Unknown;
        }
    }

    /** For a data packet: the body, decrypted if it was sent encrypted. */
    public byte[] dataBody(final XiaomiAuth auth) {
        final byte[] body = new byte[Math.max(0, payload.length - 2)];
        System.arraycopy(payload, 2, body, 0, body.length);
        if (payload.length >= 2 && (payload[1] & 0xff) == OPCODE_ENCRYPTED) {
            return auth.decryptV2(body);
        }
        return body;
    }

    /** For a session config packet: its opcode, or -1. */
    public int sessionOpCode() {
        return payload.length > 0 ? payload[0] & 0xff : -1;
    }

    /** CRC-16/ARC (poly 0x8005 reflected, init 0, xorout 0). */
    static int crc16Arc(final byte[] data) {
        int crc = 0;
        for (final byte b : data) {
            for (int j = 0; j < 8; j++) {
                crc <<= 1;
                if ((((crc >> 16) & 1) ^ ((b >> j) & 1)) == 1) {
                    crc ^= 0x8005;
                }
            }
        }
        return Integer.reverse(crc) >>> 16;
    }
}

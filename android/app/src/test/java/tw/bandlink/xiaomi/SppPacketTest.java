package tw.bandlink.xiaomi;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

public class SppPacketTest {

    @Test
    public void crc16ArcMatchesStandardCheckValue() {
        // CRC-16/ARC check value for "123456789" is 0xBB3D.
        assertEquals(0xBB3D, SppPacketV2.crc16Arc("123456789".getBytes(StandardCharsets.US_ASCII)));
        assertEquals(0, SppPacketV2.crc16Arc(new byte[0]));
    }

    @Test
    public void decodesNackCapturedFromMiBand10() {
        // Same capture Gadgetbridge uses in XiaomiSppPacketV2Test.
        final byte[] captured = {(byte) 0xa5, (byte) 0xa5, 0x00, (byte) 0xf6, 0x00, 0x00, 0x00, 0x00};
        final SppPacketV2 p = SppPacketV2.decode(captured);
        assertNotNull(p);
        assertEquals(SppPacketV2.TYPE_NACK, p.type);
        assertEquals(0xf6, p.sequenceNumber);
        assertEquals(8, SppPacketV2.frameLength(captured, captured.length));
    }

    @Test
    public void ackFrameRoundTrip() {
        final byte[] ack = SppPacketV2.ack(0xf2);
        assertArrayEquals(new byte[]{(byte) 0xa5, (byte) 0xa5, 0x01, (byte) 0xf2, 0, 0, 0, 0}, ack);
        final SppPacketV2 p = SppPacketV2.decode(ack);
        assertNotNull(p);
        assertEquals(SppPacketV2.TYPE_ACK, p.type);
        assertEquals(0xf2, p.sequenceNumber);
    }

    @Test
    public void rejectsChecksumMismatchAndTruncation() {
        assertNull(SppPacketV2.decode(new byte[]{
                (byte) 0xa5, (byte) 0xa5, 0x03, 0x01, 0x02, 0x00, (byte) 0xff, (byte) 0xff, 0x01, 0x02}));
        final byte[] truncated = {(byte) 0xa5, (byte) 0xa5, 0x03, 0x01, 0x06, 0x00, 0x00, 0x00};
        assertNull(SppPacketV2.decode(truncated));
        assertEquals(0, SppPacketV2.frameLength(truncated, truncated.length));
    }

    @Test
    public void plaintextDataPacketRoundTrip() {
        final byte[] body = {1, 2, 3, 4};
        final byte[] payload = SppPacketV2.dataPayload(Channel.Authentication, body, null);
        assertEquals(SppPacketV2.RAW_CHANNEL_PROTOBUF, payload[0]);
        assertEquals(SppPacketV2.OPCODE_PLAINTEXT, payload[1]);

        final byte[] frame = SppPacketV2.encodeFrame(SppPacketV2.TYPE_DATA, 7, payload);
        final SppPacketV2 p = SppPacketV2.decode(frame);
        assertNotNull(p);
        assertEquals(SppPacketV2.TYPE_DATA, p.type);
        assertEquals(7, p.sequenceNumber);
        assertEquals(Channel.ProtobufCommand, p.dataChannel());
        assertArrayEquals(body, p.dataBody(null));
    }

    @Test
    public void sessionStartRequestIsWellFormed() {
        final byte[] frame = SppPacketV2.sessionStartRequest();
        final SppPacketV2 p = SppPacketV2.decode(frame);
        assertNotNull(p);
        assertEquals(SppPacketV2.TYPE_SESSION_CONFIG, p.type);
        assertEquals(SppPacketV2.SESSION_START_REQUEST, p.sessionOpCode());
    }

    @Test
    public void v1VersionRequestMatchesGadgetbridgeLayout() {
        // preamble, channel 0, flags 0x80|0x40 (needsResponse), size 3, opcode READ, serial 0, plain, epilogue
        assertArrayEquals(new byte[]{
                (byte) 0xba, (byte) 0xdc, (byte) 0xfe, 0x00, (byte) 0xc0, 0x03, 0x00, 0x00, 0x00, 0x00, (byte) 0xef,
        }, SppPacketV1.versionRequest());
    }

    @Test
    public void v1DecodeVersionResponse() {
        // A plausible version response carrying payload {0x02, 0x00}.
        final byte[] frame = {
                (byte) 0xba, (byte) 0xdc, (byte) 0xfe, 0x00, (byte) 0x80, 0x05, 0x00,
                0x01, 0x00, 0x00, 0x02, 0x00, (byte) 0xef,
        };
        assertEquals(frame.length, SppPacketV1.frameLength(frame, frame.length));
        assertEquals(0, SppPacketV1.frameLength(frame, frame.length - 1));
        final SppPacketV1 p = SppPacketV1.decode(frame);
        assertNotNull(p);
        assertEquals(Channel.Version, p.channel);
        assertArrayEquals(new byte[]{0x02, 0x00}, p.payload);
    }
}

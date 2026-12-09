package tw.bandlink.xiaomi;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.CRC32;

public class UploadAndWatchfaceTest {
    private static byte[] sample(final int n) {
        final byte[] b = new byte[n];
        for (int i = 0; i < n; i++) {
            b[i] = (byte) (i * 31 + 7);
        }
        return b;
    }

    @Test
    public void uploadChunksReassembleToPayloadWithCrc() {
        final byte[] file = sample(5000);
        final List<byte[]> chunks = DataUpload.chunks(DataUpload.KIND_WATCHFACE, file, 0, 1024);
        final int payloadLen = 2 + 16 + 4 + file.length + 4;
        assertEquals((payloadLen + 1019) / 1020, chunks.size());

        final ByteArrayOutputStream joined = new ByteArrayOutputStream();
        for (int i = 0; i < chunks.size(); i++) {
            final byte[] c = chunks.get(i);
            assertTrue(c.length <= 1024);
            final ByteBuffer h = ByteBuffer.wrap(c).order(ByteOrder.LITTLE_ENDIAN);
            assertEquals(chunks.size(), h.getShort() & 0xffff);
            assertEquals(i + 1, h.getShort() & 0xffff);
            joined.write(c, 4, c.length - 4);
        }
        final byte[] p = joined.toByteArray();
        assertEquals(payloadLen, p.length);
        assertEquals(0, p[0]);
        assertEquals(DataUpload.KIND_WATCHFACE, p[1]);
        final ByteBuffer b = ByteBuffer.wrap(p).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(file.length, b.getInt(18));
        final CRC32 crc = new CRC32();
        crc.update(p, 0, p.length - 4);
        assertEquals((int) crc.getValue(), b.getInt(p.length - 4));
        final byte[] body = new byte[file.length];
        System.arraycopy(p, 22, body, 0, file.length);
        assertArrayEquals(file, body);
    }

    @Test
    public void uploadResumeSkipsSentBytes() {
        final byte[] file = sample(3000);
        final List<byte[]> chunks = DataUpload.chunks(DataUpload.KIND_WATCHFACE, file, 1000, 4096);
        assertEquals(1, chunks.size());
        assertEquals(4 + 22 + 2000 + 4, chunks.get(0).length);
    }

    @Test
    public void detectsV2WatchfaceHeader() {
        final byte[] f = new byte[0x200];
        f[0] = 0x5A;
        f[1] = (byte) 0xA5;
        final byte[] id = "367920001".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(id, 0, f, 0x28, id.length);
        final byte[] name = "Dot".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(name, 0, f, 0x68, name.length);
        final WatchfaceFile w = WatchfaceFile.inspect(f);
        assertTrue(w.valid);
        assertEquals("v2", w.format);
        assertEquals("367920001", w.id);
        assertEquals("Dot", w.name);
    }

    @Test
    public void rejectsNonWatchfaces() {
        assertFalse(WatchfaceFile.inspect(new byte[10]).valid);
        assertFalse(WatchfaceFile.inspect(sample(4096)).valid);
        final byte[] f = new byte[0x200];
        f[0] = 0x5A;
        f[1] = (byte) 0xA5;
        f[0x28] = 'x';
        assertFalse(WatchfaceFile.inspect(f).valid);
    }

    @Test
    public void v3HasNoIdSoCannotBeInstalled() {
        final byte[] f = new byte[0x200];
        final byte[] hdr = {0, 0, 6, 7, 0, 2, 0, 1};
        System.arraycopy(hdr, 0, f, 0, hdr.length);
        final WatchfaceFile w = WatchfaceFile.inspect(f);
        assertTrue(w.valid);
        assertEquals("v3", w.format);
        assertNull(w.id);
    }
}

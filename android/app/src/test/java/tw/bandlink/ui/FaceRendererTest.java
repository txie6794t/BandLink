package tw.bandlink.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Paths;

import tw.bandlink.features.HeartZones;

public class FaceRendererTest {
    /** Count little-endian u16 occurrences of v at even-aligned list value slots (cheap whole-file scan). */
    private static int count(final byte[] d, final int v) {
        final ByteBuffer b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
        int n = 0;
        for (int i = 0; i + 2 <= d.length; i++) {
            if ((b.getShort(i) & 0xFFFF) == v) {
                n++;
            }
        }
        return n;
    }

    @Test
    public void wordsFaceGetsHeartThresholds() throws Exception {
        final byte[] face = Files.readAllBytes(Paths.get("src/main/assets/watchfaces/917000178.bin"));
        assertTrue(count(face, HeartZones.AEROBIC_PLACEHOLDER) >= 1);
        final byte[] out = FaceRenderer.replaceListValues(face,
                new int[]{HeartZones.AEROBIC_PLACEHOLDER, HeartZones.ANAEROBIC_PLACEHOLDER}, new int[]{132, 151});
        assertEquals(face.length, out.length);
        assertEquals(0, count(out, HeartZones.AEROBIC_PLACEHOLDER));
        assertEquals(0, count(out, HeartZones.ANAEROBIC_PLACEHOLDER));
        int diff = 0;
        for (int i = 0; i < face.length; i++) {
            if (face[i] != out[i]) {
                diff++;
            }
        }
        assertTrue("only the two thresholds change", diff > 0 && diff <= 4);
    }

    @Test
    public void zonesFromAge() {
        assertEquals(189, HeartZones.max(31));
        assertEquals(132, HeartZones.aerobic(31));
        assertEquals(151, HeartZones.anaerobic(31));
    }
}

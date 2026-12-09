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
    public void replaceIsNoOpWithoutPlaceholders() throws Exception {
        // Since 8.5 the word clocks show battery dots, so no bundled face carries the heart placeholders.
        final byte[] face = Files.readAllBytes(Paths.get("src/main/assets/watchfaces/917000211.bin"));
        assertEquals(0, count(face, HeartZones.AEROBIC_PLACEHOLDER));
        final byte[] out = FaceRenderer.replaceListValues(face,
                new int[]{HeartZones.AEROBIC_PLACEHOLDER, HeartZones.ANAEROBIC_PLACEHOLDER}, new int[]{132, 151});
        assertTrue(java.util.Arrays.equals(face, out));
    }

    @Test
    public void zonesFromAge() {
        assertEquals(189, HeartZones.max(31));
        assertEquals(132, HeartZones.aerobic(31));
        assertEquals(151, HeartZones.anaerobic(31));
    }
}

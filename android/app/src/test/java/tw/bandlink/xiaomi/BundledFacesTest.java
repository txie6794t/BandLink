package tw.bandlink.xiaomi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;

/** Every watchface bundled in assets is accepted by the app's own file check. */
public class BundledFacesTest {
    private static final File DIR = new File("src/main/assets/watchfaces");

    @Test
    public void allBundledFacesPassInspect() throws Exception {
        final File[] bins = DIR.listFiles((d, n) -> n.endsWith(".bin"));
        assertTrue("no bundled faces in " + DIR.getAbsolutePath(), bins != null && bins.length == 40);
        final Set<String> ids = new HashSet<>();
        for (final File f : bins) {
            final byte[] data = Files.readAllBytes(f.toPath());
            final WatchfaceFile info = WatchfaceFile.inspect(data);
            assertTrue(f.getName() + ": " + info.error, info.valid);
            assertEquals(f.getName(), info.id + ".bin");
            assertTrue(ids.add(info.id));
            assertTrue(f.getName() + " preview missing", new File(DIR, info.id + ".png").isFile());
        }
    }

    @Test
    public void indexMatchesFiles() throws Exception {
        final String json = new String(Files.readAllBytes(new File(DIR, "index.json").toPath()), StandardCharsets.UTF_8);
        final JSONArray arr = new JSONArray(json);
        assertEquals(40, arr.length());
        for (int i = 0; i < arr.length(); i++) {
            final JSONObject o = arr.getJSONObject(i);
            final File bin = new File(DIR, o.getString("id") + ".bin");
            assertTrue(bin.isFile());
            assertEquals(bin.length(), o.getInt("size"));
        }
    }
}

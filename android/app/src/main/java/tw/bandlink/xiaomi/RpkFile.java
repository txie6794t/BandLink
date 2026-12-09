package tw.bandlink.xiaomi;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Reads package, name and version from a band app (.rpk = zip with manifest.json), like GB's XiaomiFWHelper. */
public final class RpkFile {
    public final boolean valid;
    public final String error;
    public final String id;
    public final String name;
    public final String versionName;
    public final int versionCode;

    private RpkFile(final String error, final String id, final String name, final String versionName, final int versionCode) {
        this.valid = error == null;
        this.error = error;
        this.id = id;
        this.name = name;
        this.versionName = versionName;
        this.versionCode = versionCode;
    }

    public static RpkFile parse(final byte[] bytes) {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                if (!"manifest.json".equals(e.getName())) {
                    continue;
                }
                final ByteArrayOutputStream out = new ByteArrayOutputStream();
                final byte[] buf = new byte[4096];
                int n;
                while ((n = zip.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
                final JSONObject m = new JSONObject(out.toString(StandardCharsets.UTF_8.name()));
                return new RpkFile(null, m.getString("package"), m.optString("name", m.getString("package")),
                        m.optString("versionName", ""), m.optInt("versionCode", 1));
            }
            return new RpkFile("檔案裡沒有 manifest.json，不是手環 App（.rpk）", null, null, null, 0);
        } catch (final IOException | JSONException ex) {
            return new RpkFile("讀不懂這個檔案：" + ex.getMessage(), null, null, null, 0);
        }
    }
}

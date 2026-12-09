package tw.bandlink.features;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The watchfaces shipped inside the APK (assets/watchfaces), built by tools/watchface/build.py.
 */
public final class BuiltinFaces {
    public static final class Entry {
        public final String id;
        public final String name;
        public final String category;
        public final String description;
        public final int size;
        /** What each mark on the face means: [symbol, meaning] pairs. */
        public final List<String[]> legend = new ArrayList<>();

        Entry(final String id, final String name, final String category, final String description, final int size) {
            this.id = id;
            this.name = name;
            this.category = category;
            this.description = description;
            this.size = size;
        }
    }

    private static final String DIR = "watchfaces/";

    private final Context context;
    private final List<Entry> entries = new ArrayList<>();
    private final Map<String, Entry> byId = new HashMap<>();
    private static final String OLD_DIR = "oldfaces/";
    private final Map<String, Bitmap> previews = new HashMap<>();

    public BuiltinFaces(final Context context) {
        this.context = context.getApplicationContext();
        try {
            final JSONArray arr = new JSONArray(new String(read(DIR + "index.json"), StandardCharsets.UTF_8));
            for (int i = 0; i < arr.length(); i++) {
                final JSONObject o = arr.getJSONObject(i);
                final Entry e = new Entry(o.getString("id"), o.getString("name"), o.getString("category"),
                        o.optString("description", ""), o.optInt("size", 0));
                final JSONArray lg = o.optJSONArray("legend");
                for (int j = 0; lg != null && j < lg.length(); j++) {
                    final JSONArray pair = lg.getJSONArray(j);
                    e.legend.add(new String[]{pair.getString(0), pair.getString(1)});
                }
                entries.add(e);
                byId.put(e.id, e);
            }
        } catch (final IOException | JSONException e) {
            // No bundled faces: the market just shows the band's own list.
        }
    }

    public List<Entry> all() {
        return Collections.unmodifiableList(entries);
    }

    public Entry get(final String id) {
        return byId.get(id);
    }

    /** Entries grouped by category, in bundle order. */
    public Map<String, List<Entry>> byCategory() {
        final Map<String, List<Entry>> out = new LinkedHashMap<>();
        for (final Entry e : entries) {
            List<Entry> list = out.get(e.category);
            if (list == null) {
                list = new ArrayList<>();
                out.put(e.category, list);
            }
            list.add(e);
        }
        return out;
    }

    /**
     * Half-size preview (106x260), cached. Works for every face BandLink ever shipped: retired ones keep
     * their preview in assets/oldfaces so the band picture still matches when one of them is on the band.
     */
    public Bitmap preview(final String id) {
        if (previews.containsKey(id)) {
            return previews.get(id);
        }
        Bitmap b = null;
        final String path = byId.containsKey(id) ? DIR + id + ".png" : OLD_DIR + id + ".png";
        if (id.startsWith("917000")) {
            try (InputStream in = context.getAssets().open(path)) {
                b = BitmapFactory.decodeStream(in);
            } catch (final IOException e) {
                b = null;
            }
        }
        previews.put(id, b);
        return b;
    }

    private String rendererId;
    private tw.bandlink.ui.FaceRenderer renderer;

    /** Live renderer for a bundled face (one kept at a time), or null for faces we have no .bin of. */
    public tw.bandlink.ui.FaceRenderer renderer(final String id) {
        final String key = id + "/" + HeartZones.age(new tw.bandlink.BandPrefs(context));
        if (key.equals(rendererId)) {
            return renderer;
        }
        rendererId = key;
        renderer = null;
        if (byId.containsKey(id)) {
            try {
                renderer = new tw.bandlink.ui.FaceRenderer(bytes(id));
            } catch (final IOException | RuntimeException e) {
                renderer = null;
            }
        }
        return renderer;
    }

    /** The face file, with the wearer's heart-rate thresholds written into faces that carry placeholders. */
    public byte[] bytes(final String id) throws IOException {
        final int age = HeartZones.age(new tw.bandlink.BandPrefs(context));
        return tw.bandlink.ui.FaceRenderer.replaceListValues(read(DIR + id + ".bin"),
                new int[]{HeartZones.AEROBIC_PLACEHOLDER, HeartZones.ANAEROBIC_PLACEHOLDER},
                new int[]{HeartZones.aerobic(age), HeartZones.anaerobic(age)});
    }

    private byte[] read(final String path) throws IOException {
        try (InputStream in = context.getAssets().open(path)) {
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] buf = new byte[32 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }
}

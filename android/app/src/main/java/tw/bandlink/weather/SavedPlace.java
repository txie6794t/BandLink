package tw.bandlink.weather;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A weather place: a city the user saved, or the one found by auto location. */
public final class SavedPlace {
    /** Key of the auto-location entry (never stored in the saved list). */
    public static final String AUTO = "auto";

    public final String name;
    public final double lat;
    public final double lon;

    public SavedPlace(final String name, final double lat, final double lon) {
        this.name = name;
        this.lat = lat;
        this.lon = lon;
    }

    /** Stable id for a saved place (name plus coordinates rounded to ~1 km). */
    public String key() {
        return String.format(Locale.ROOT, "%s@%.2f,%.2f", name, lat, lon);
    }

    public static String toJson(final List<SavedPlace> places) {
        final JSONArray a = new JSONArray();
        for (final SavedPlace p : places) {
            try {
                a.put(new JSONObject().put("name", p.name).put("lat", p.lat).put("lon", p.lon));
            } catch (final JSONException ignored) {
                // only finite doubles are stored
            }
        }
        return a.toString();
    }

    public static List<SavedPlace> fromJson(final String json) {
        final List<SavedPlace> out = new ArrayList<>();
        if (json == null || json.isEmpty()) {
            return out;
        }
        try {
            final JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                final JSONObject o = a.getJSONObject(i);
                out.add(new SavedPlace(o.getString("name"), o.getDouble("lat"), o.getDouble("lon")));
            }
        } catch (final JSONException ignored) {
            // corrupt list: start over
        }
        return out;
    }
}

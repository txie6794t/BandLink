package tw.bandlink.weather;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Open-Meteo client (free, no API key). Blocking calls: run them off the main thread.
 * Only the city name (geocoding) or coordinates (forecast) are sent.
 */
public final class OpenMeteo {
    public static final class Place {
        public final String name;
        public final String detail;
        public final double lat;
        public final double lon;

        Place(final String name, final String detail, final double lat, final double lon) {
            this.name = name;
            this.detail = detail;
            this.lat = lat;
            this.lon = lon;
        }
    }

    private static final int TIMEOUT_MS = 15_000;

    private OpenMeteo() {
    }

    public static List<Place> searchCity(final String query) throws IOException {
        final String url = "https://geocoding-api.open-meteo.com/v1/search?count=8&language=zh&format=json&name="
                + URLEncoder.encode(query.trim(), "UTF-8");
        try {
            return parsePlaces(new JSONObject(get(url)));
        } catch (final JSONException e) {
            throw new IOException("地名查詢回應格式錯誤", e);
        }
    }

    public static WeatherData forecast(final String placeName, final double lat, final double lon) throws IOException {
        final String coords = String.format(Locale.ROOT, "latitude=%.4f&longitude=%.4f", lat, lon);
        final String url = "https://api.open-meteo.com/v1/forecast?" + coords
                + "&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m,"
                + "wind_direction_10m,surface_pressure,uv_index"
                + "&hourly=temperature_2m,weather_code,wind_speed_10m,wind_direction_10m"
                + "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset"
                + "&timezone=auto&forecast_days=7&forecast_hours=24&timeformat=unixtime";
        final WeatherData data;
        try {
            data = parseForecast(new JSONObject(get(url)));
        } catch (final JSONException e) {
            throw new IOException("天氣回應格式錯誤", e);
        }
        data.placeName = placeName;
        // Air quality is a separate API; weather is still useful without it.
        try {
            final JSONObject aq = new JSONObject(get(
                    "https://air-quality-api.open-meteo.com/v1/air-quality?" + coords + "&current=us_aqi"));
            data.current.aqi = (int) Math.round(aq.getJSONObject("current").optDouble("us_aqi", -1));
        } catch (final IOException | JSONException ignored) {
            data.current.aqi = -1;
        }
        return data;
    }

    static List<Place> parsePlaces(final JSONObject json) throws JSONException {
        final List<Place> out = new ArrayList<>();
        final JSONArray results = json.optJSONArray("results");
        if (results == null) {
            return out;
        }
        for (int i = 0; i < results.length(); i++) {
            final JSONObject r = results.getJSONObject(i);
            final StringBuilder detail = new StringBuilder();
            for (final String k : new String[]{"admin2", "admin1", "country"}) {
                final String v = r.optString(k, "");
                if (!v.isEmpty()) {
                    if (detail.length() > 0) {
                        detail.append("・");
                    }
                    detail.append(v);
                }
            }
            out.add(new Place(r.getString("name"), detail.toString(),
                    r.getDouble("latitude"), r.getDouble("longitude")));
        }
        return out;
    }

    static WeatherData parseForecast(final JSONObject json) throws JSONException {
        final WeatherData d = new WeatherData();
        d.fetchedAt = System.currentTimeMillis() / 1000;

        final JSONObject cur = json.getJSONObject("current");
        d.current.temperature = (int) Math.round(cur.getDouble("temperature_2m"));
        d.current.humidity = (int) Math.round(cur.optDouble("relative_humidity_2m", 0));
        d.current.wmoCode = cur.optInt("weather_code", 3);
        d.current.windKmh = cur.optDouble("wind_speed_10m", 0);
        d.current.windDirection = (int) Math.round(cur.optDouble("wind_direction_10m", 0));
        d.current.pressureHpa = cur.optDouble("surface_pressure", 0);
        d.current.uvIndex = cur.optDouble("uv_index", 0);

        final JSONObject daily = json.getJSONObject("daily");
        final JSONArray dCode = daily.getJSONArray("weather_code");
        final JSONArray dMax = daily.getJSONArray("temperature_2m_max");
        final JSONArray dMin = daily.getJSONArray("temperature_2m_min");
        final JSONArray dRise = daily.optJSONArray("sunrise");
        final JSONArray dSet = daily.optJSONArray("sunset");
        for (int i = 0; i < dCode.length(); i++) {
            final WeatherData.Day day = new WeatherData.Day();
            day.wmoCode = dCode.optInt(i, 3);
            day.max = (int) Math.round(dMax.optDouble(i, 0));
            day.min = (int) Math.round(dMin.optDouble(i, 0));
            day.sunrise = dRise != null ? dRise.optLong(i, 0) : 0;
            day.sunset = dSet != null ? dSet.optLong(i, 0) : 0;
            d.days.add(day);
        }

        final JSONObject hourly = json.getJSONObject("hourly");
        final JSONArray hTime = hourly.getJSONArray("time");
        final JSONArray hTemp = hourly.getJSONArray("temperature_2m");
        final JSONArray hCode = hourly.getJSONArray("weather_code");
        final JSONArray hWind = hourly.optJSONArray("wind_speed_10m");
        final JSONArray hDir = hourly.optJSONArray("wind_direction_10m");
        for (int i = 0; i < hTime.length(); i++) {
            final WeatherData.Hour h = new WeatherData.Hour();
            h.time = hTime.optLong(i, 0);
            h.temperature = (int) Math.round(hTemp.optDouble(i, 0));
            h.wmoCode = hCode.optInt(i, 3);
            h.windKmh = hWind != null ? hWind.optDouble(i, 0) : 0;
            h.windDirection = hDir != null ? (int) Math.round(hDir.optDouble(i, 0)) : 0;
            d.hours.add(h);
        }
        return d;
    }

    private static String get(final String url) throws IOException {
        final HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(TIMEOUT_MS);
        c.setReadTimeout(TIMEOUT_MS);
        c.setRequestProperty("User-Agent", "BandLink");
        try {
            final int code = c.getResponseCode();
            if (code != 200) {
                throw new IOException("HTTP " + code);
            }
            try (InputStream in = c.getInputStream()) {
                final ByteArrayOutputStream out = new ByteArrayOutputStream();
                final byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
                return out.toString(StandardCharsets.UTF_8.name());
            }
        } finally {
            c.disconnect();
        }
    }
}

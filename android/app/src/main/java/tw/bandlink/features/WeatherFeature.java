package tw.bandlink.features;

import android.os.Handler;
import android.os.Looper;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import tw.bandlink.BandManager;
import tw.bandlink.BandPrefs;
import tw.bandlink.proto.xiaomi.XiaomiProto;
import tw.bandlink.weather.Locator;
import tw.bandlink.weather.OpenMeteo;
import tw.bandlink.weather.SavedPlace;
import tw.bandlink.weather.WeatherData;
import tw.bandlink.xiaomi.WeatherCommands;

/**
 * Weather for the band: either where the phone is (auto location, county/city level) or a city the
 * user picked. Fetched from Open-Meteo and pushed after connecting, when the band asks (10/3), every
 * 10 minutes while connected, and on demand. Also fetches any saved city just for viewing in the app.
 */
public final class WeatherFeature implements BandManager.Feature {
    private static final long REFRESH_MS = 10 * 60 * 1000L;
    /** Data younger than this is pushed as is when the band asks. */
    private static final long FRESH_SECONDS = 10 * 60;

    private final BandManager band;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService net = Executors.newSingleThreadExecutor();
    private final Runnable periodic = new Runnable() {
        @Override
        public void run() {
            refresh(true);
            main.postDelayed(this, REFRESH_MS);
        }
    };

    private WeatherData latest;
    private String latestKey = "";
    private String error = "";
    private boolean updating = false;
    private long pushedAt = 0;
    /** Weather of saved places viewed in the app (not sent to the band), by SavedPlace.key(). */
    private final Map<String, WeatherData> viewed = new HashMap<>();
    private final Map<String, String> viewErrors = new HashMap<>();
    private final Set<String> viewing = new HashSet<>();

    public WeatherFeature(final BandManager band) {
        this.band = band;
    }

    /** Weather for the band's place (auto or the picked city). */
    public WeatherData latest() {
        return latest;
    }

    public String error() {
        return error;
    }

    public boolean updating() {
        return updating;
    }

    /** Unix seconds of the last push to the band, 0 if never. */
    public long pushedAt() {
        return pushedAt;
    }

    /** Key of the place the band gets: SavedPlace.AUTO or a saved place's key; "" if none set up. */
    public String sourceKey() {
        final BandPrefs p = band.prefs();
        if (p.weatherAuto()) {
            return SavedPlace.AUTO;
        }
        return p.hasCity() ? new SavedPlace(p.cityName(), p.cityLat(), p.cityLon()).key() : "";
    }

    /** Name to show for the band's place. */
    public String sourceName() {
        final BandPrefs p = band.prefs();
        if (p.weatherAuto()) {
            final SavedPlace a = p.autoPlace();
            return a != null ? a.name : "自動定位";
        }
        return p.hasCity() ? p.cityName() : "";
    }

    public boolean hasSource() {
        return band.prefs().weatherAuto() || band.prefs().hasCity();
    }

    /** Band gets the weather where the phone is. */
    public void useAuto() {
        band.prefs().setWeatherAuto(true);
        latest = null;
        refresh(true);
    }

    /** Band gets this city's weather. */
    public void usePlace(final SavedPlace p) {
        band.prefs().setCity(p.name, p.lat, p.lon);
        band.prefs().setWeatherAuto(false);
        final WeatherData seen = viewed.get(p.key());
        latest = seen;
        latestKey = p.key();
        if (seen != null && System.currentTimeMillis() / 1000 - seen.fetchedAt < FRESH_SECONDS) {
            pushToBand();
            band.notifyObservers();
        } else {
            refresh(true);
        }
    }

    /** Weather of a saved place for viewing; the band's own place returns {@link #latest()}. */
    public WeatherData cached(final String key) {
        return key.equals(latestKey) ? latest : viewed.get(key);
    }

    public boolean viewing(final String key) {
        return viewing.contains(key);
    }

    public String viewError(final String key) {
        final String e = viewErrors.get(key);
        return e == null ? "" : e;
    }

    /** Fetch a saved place just for viewing (not sent to the band). */
    public void view(final SavedPlace p, final boolean force) {
        final String key = p.key();
        final WeatherData have = viewed.get(key);
        if (viewing.contains(key) || (!force && have != null
                && System.currentTimeMillis() / 1000 - have.fetchedAt < FRESH_SECONDS)) {
            return;
        }
        viewing.add(key);
        viewErrors.remove(key);
        band.notifyObservers();
        net.execute(() -> {
            try {
                final WeatherData data = OpenMeteo.forecast(p.name, p.lat, p.lon);
                main.post(() -> {
                    viewing.remove(key);
                    viewed.put(key, data);
                    band.notifyObservers();
                });
            } catch (final IOException e) {
                main.post(() -> {
                    viewing.remove(key);
                    viewErrors.put(key, "天氣抓取失敗：" + e.getMessage());
                    band.notifyObservers();
                });
            }
        });
    }

    /** Fetch the band's place now (locating the phone first in auto mode); push when connected and {@code push}. */
    public void refresh(final boolean push) {
        final BandPrefs prefs = band.prefs();
        if (!hasSource()) {
            error = "還沒設定天氣地點";
            band.notifyObservers();
            return;
        }
        if (updating) {
            return;
        }
        updating = true;
        error = "";
        band.notifyObservers();
        final boolean auto = prefs.weatherAuto();
        final SavedPlace fixed = auto ? null : new SavedPlace(prefs.cityName(), prefs.cityLat(), prefs.cityLon());
        net.execute(() -> {
            SavedPlace place = fixed;
            String locateError = "";
            if (auto) {
                try {
                    place = Locator.locate(band.context());
                } catch (final IOException e) {
                    locateError = e.getMessage();
                    place = prefs.autoPlace();  // keep using the last place we found
                }
            }
            if (place == null) {
                final String msg = "自動定位失敗：" + locateError;
                main.post(() -> {
                    updating = false;
                    error = msg;
                    band.log(msg);
                    band.notifyObservers();
                });
                return;
            }
            final SavedPlace target = place;
            final String note = locateError;
            try {
                final WeatherData data = OpenMeteo.forecast(target.name, target.lat, target.lon);
                main.post(() -> {
                    updating = false;
                    if (auto) {
                        final SavedPlace before = prefs.autoPlace();
                        prefs.setAutoPlace(target);
                        if (before == null || !before.name.equals(target.name)) {
                            band.log("自動定位：" + target.name);
                        }
                    }
                    latest = data;
                    latestKey = auto ? SavedPlace.AUTO : target.key();
                    error = note.isEmpty() ? "" : "定位失敗（" + note + "），先用上次的地點";
                    band.log("天氣更新：" + target.name + " " + data.current.temperature + "°C");
                    if (push) {
                        pushToBand();
                    }
                    band.notifyObservers();
                });
            } catch (final IOException e) {
                main.post(() -> {
                    updating = false;
                    error = "天氣抓取失敗：" + e.getMessage();
                    band.log(error);
                    band.notifyObservers();
                });
            }
        });
    }

    /** Refresh if the band's data is older than {@code maxAgeSeconds} (or missing). */
    public void refreshIfOlder(final long maxAgeSeconds) {
        if (latest == null || System.currentTimeMillis() / 1000 - latest.fetchedAt > maxAgeSeconds) {
            refresh(true);
        }
    }

    private void pushToBand() {
        if (latest == null || !band.isConnected()) {
            return;
        }
        for (final XiaomiProto.Command cmd : WeatherCommands.pushAll(latest, TimeZone.getDefault())) {
            band.send(cmd);
        }
        pushedAt = System.currentTimeMillis() / 1000;
        band.log("天氣已送到手環");
    }

    // ------------------------------------------------------------------ Feature

    @Override
    public boolean handles(final int commandType) {
        return commandType == WeatherCommands.TYPE;
    }

    @Override
    public void onConnected() {
        refresh(true);
        main.removeCallbacks(periodic);
        main.postDelayed(periodic, REFRESH_MS);
    }

    @Override
    public void onCommand(final XiaomiProto.Command cmd) {
        if (cmd.getSubtype() == WeatherCommands.CMD_BAND_REQUESTS_WEATHER) {
            final long now = System.currentTimeMillis() / 1000;
            if (latest != null && now - latest.fetchedAt < FRESH_SECONDS) {
                pushToBand();
            } else {
                refresh(true);
            }
            return;
        }
        if (cmd.hasStatus() && cmd.getStatus() != 0) {
            // status 1 = this band does not support that weather command; harmless
            band.log("天氣指令 10/" + cmd.getSubtype() + " 回應 status=" + cmd.getStatus());
        }
    }

    @Override
    public void onDisconnected() {
        main.removeCallbacks(periodic);
    }
}

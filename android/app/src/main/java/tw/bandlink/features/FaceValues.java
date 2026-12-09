package tw.bandlink.features;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;

import tw.bandlink.BandApp;
import tw.bandlink.BandManager;
import tw.bandlink.BandPrefs;
import tw.bandlink.weather.WeatherCodes;
import tw.bandlink.weather.WeatherData;

/**
 * The values a watchface reads, keyed by data source id (see tools/watchface/xface.py SRC), filled from
 * what the phone knows: the clock, the weather it sent the band, and the band's live stats.
 */
public final class FaceValues {
    private FaceValues() {
    }

    public static Map<String, Integer> now(final BandApp app) {
        final Map<String, Integer> v = new HashMap<>();
        final Calendar c = Calendar.getInstance();
        v.put("0811", c.get(Calendar.HOUR_OF_DAY));
        v.put("1011", c.get(Calendar.MINUTE));
        v.put("1812", c.get(Calendar.DAY_OF_MONTH));
        v.put("1012", c.get(Calendar.MONTH) + 1);
        v.put("0812", c.get(Calendar.YEAR));
        v.put("2012", c.get(Calendar.DAY_OF_WEEK) - 1);  // Sunday 0 .. Saturday 6
        v.put("0813", c.get(Calendar.AM_PM));

        final BandManager band = app.band();
        v.put("0841", Math.max(0, band.battery()));
        v.put("2041", band.isConnected() ? 1 : 0);

        final HealthFeature h = app.health();
        final int steps = Math.max(0, h.steps());
        final int cal = Math.max(0, h.calories());
        v.put("0821", steps);
        v.put("0823", cal);
        // The band's face shows its own last reading, which the phone only sees while live stats run. Use the
        // last one we got; with none, a worn and connected band is at least in the rest zone.
        int hr = h.heartRate() > 0 ? h.heartRate() : h.lastHeartRate();
        if (hr <= 0 && band.isConnected()) {
            hr = 1;
        }
        v.put("0822", Math.max(0, hr));
        v.put("0824", Math.max(0, h.standingHours()));
        v.put("1021", percent(steps, band.prefs().getInt(BandPrefs.GOAL_STEPS)));
        v.put("1023", percent(cal, band.prefs().getInt(BandPrefs.GOAL_CALORIES)));

        final WeatherData w = app.weather().latest();
        if (w != null) {
            v.put("3031", WeatherCodes.toXiaomi(w.current.wmoCode));
            v.put("2031", w.current.temperature);
            if (!w.days.isEmpty()) {
                final WeatherData.Day d = w.days.get(0);
                v.put("1832", d.max);
                v.put("2032", d.min);
                v.put("209031", d.sunrise > 0 ? hourOf(d.sunrise) : 6);
                v.put("309031", d.sunset > 0 ? hourOf(d.sunset) : 18);
            }
        }
        return v;
    }

    private static int percent(final int value, final int goal) {
        return goal <= 0 ? 0 : Math.min(100, value * 100 / goal);
    }

    private static int hourOf(final long unixSeconds) {
        final Calendar c = Calendar.getInstance();
        c.setTimeInMillis(unixSeconds * 1000);
        return c.get(Calendar.HOUR_OF_DAY);
    }
}

package tw.bandlink;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * App-private settings. The auth key lives only here (never in source code or git).
 */
public final class BandPrefs {
    private static final String FILE = "band";
    private static final String MAC = "mac";
    private static final String KEY = "authkey";
    private static final String CITY_NAME = "city_name";
    private static final String CITY_LAT = "city_lat";
    private static final String CITY_LON = "city_lon";

    private final SharedPreferences prefs;

    public BandPrefs(final Context context) {
        prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public String mac() {
        return prefs.getString(MAC, "");
    }

    public String authKey() {
        return prefs.getString(KEY, "");
    }

    public void setBand(final String mac, final String authKey) {
        prefs.edit().putString(MAC, mac).putString(KEY, authKey).apply();
    }

    public boolean hasBand() {
        return !mac().isEmpty() && !authKey().isEmpty();
    }

    public String cityName() {
        return prefs.getString(CITY_NAME, "");
    }

    public double cityLat() {
        return Double.longBitsToDouble(prefs.getLong(CITY_LAT, Double.doubleToLongBits(Double.NaN)));
    }

    public double cityLon() {
        return Double.longBitsToDouble(prefs.getLong(CITY_LON, Double.doubleToLongBits(Double.NaN)));
    }

    public boolean hasCity() {
        return !cityName().isEmpty() && !Double.isNaN(cityLat()) && !Double.isNaN(cityLon());
    }

    public void setCity(final String name, final double lat, final double lon) {
        prefs.edit()
                .putString(CITY_NAME, name)
                .putLong(CITY_LAT, Double.doubleToLongBits(lat))
                .putLong(CITY_LON, Double.doubleToLongBits(lon))
                .apply();
    }

    // ------------------------------------------------------------------ weather places

    private static final String WEATHER_AUTO = "weather_auto";
    private static final String WEATHER_PLACES = "weather_places";
    private static final String AUTO_NAME = "weather_auto_name";
    private static final String AUTO_LAT = "weather_auto_lat";
    private static final String AUTO_LON = "weather_auto_lon";

    /** True: the band gets the weather where the phone is. False: the manual city above. */
    public boolean weatherAuto() {
        return prefs.getBoolean(WEATHER_AUTO, !hasCity());
    }

    public void setWeatherAuto(final boolean auto) {
        prefs.edit().putBoolean(WEATHER_AUTO, auto).apply();
    }

    /** Saved cities, oldest first. The manual city from earlier versions is added on first read. */
    public java.util.List<tw.bandlink.weather.SavedPlace> savedPlaces() {
        final java.util.List<tw.bandlink.weather.SavedPlace> list =
                tw.bandlink.weather.SavedPlace.fromJson(prefs.getString(WEATHER_PLACES, ""));
        if (!prefs.contains(WEATHER_PLACES) && hasCity()) {
            list.add(new tw.bandlink.weather.SavedPlace(cityName(), cityLat(), cityLon()));
            setSavedPlaces(list);
        }
        return list;
    }

    public void setSavedPlaces(final java.util.List<tw.bandlink.weather.SavedPlace> list) {
        prefs.edit().putString(WEATHER_PLACES, tw.bandlink.weather.SavedPlace.toJson(list)).apply();
    }

    /** Last place found by auto location, or null. */
    public tw.bandlink.weather.SavedPlace autoPlace() {
        final String name = prefs.getString(AUTO_NAME, "");
        if (name.isEmpty()) {
            return null;
        }
        return new tw.bandlink.weather.SavedPlace(name,
                Double.longBitsToDouble(prefs.getLong(AUTO_LAT, 0)), Double.longBitsToDouble(prefs.getLong(AUTO_LON, 0)));
    }

    public void setAutoPlace(final tw.bandlink.weather.SavedPlace p) {
        prefs.edit().putString(AUTO_NAME, p.name)
                .putLong(AUTO_LAT, Double.doubleToLongBits(p.lat))
                .putLong(AUTO_LON, Double.doubleToLongBits(p.lon)).apply();
    }

    // ------------------------------------------------------------------ profile and goals

    public static final String HEIGHT = "profile_height";
    public static final String WEIGHT = "profile_weight";
    public static final String BIRTH_YEAR = "profile_birth_year";
    public static final String BIRTH_MONTH = "profile_birth_month";
    public static final String BIRTH_DAY = "profile_birth_day";
    public static final String GENDER = "profile_gender";
    public static final String GOAL_STEPS = "goal_steps";
    public static final String GOAL_CALORIES = "goal_calories";
    public static final String GOAL_STANDING = "goal_standing";
    public static final String GOAL_MOVING = "goal_moving";

    /** Defaults for the profile and goal keys above. */
    public static int defaultFor(final String key) {
        switch (key) {
            case HEIGHT: return 170;
            case WEIGHT: return 65;
            case BIRTH_YEAR: return 1995;
            case BIRTH_MONTH: return 1;
            case BIRTH_DAY: return 1;
            case GENDER: return 1;
            case GOAL_STEPS: return 8000;
            case GOAL_CALORIES: return 400;
            case GOAL_STANDING: return 12;
            case GOAL_MOVING: return 30;
            default: return 0;
        }
    }

    public int getInt(final String key) {
        return prefs.getInt(key, defaultFor(key));
    }

    public void putInt(final String key, final int value) {
        prefs.edit().putInt(key, value).apply();
    }

    public String getString(final String key, final String def) {
        return prefs.getString(key, def);
    }

    public void putString(final String key, final String value) {
        prefs.edit().putString(key, value).apply();
    }

    public boolean getBool(final String key, final boolean def) {
        return prefs.getBoolean(key, def);
    }

    public void putBool(final String key, final boolean value) {
        prefs.edit().putBoolean(key, value).apply();
    }
}

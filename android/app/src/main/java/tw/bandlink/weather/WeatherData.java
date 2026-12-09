package tw.bandlink.weather;

import java.util.ArrayList;
import java.util.List;

/** One weather snapshot for one place, in metric units (°C, km/h, hPa). */
public final class WeatherData {
    public static final class Current {
        public int temperature;
        public int humidity;
        public int wmoCode;
        public double windKmh;
        public int windDirection;
        public double pressureHpa;
        public double uvIndex;
        /** US AQI, or -1 if unknown. */
        public int aqi = -1;
    }

    public static final class Day {
        public int wmoCode;
        public int max;
        public int min;
        /** Unix seconds, 0 if unknown. */
        public long sunrise;
        public long sunset;
    }

    public static final class Hour {
        public long time;
        public int temperature;
        public int wmoCode;
        public double windKmh;
        public int windDirection;
    }

    public String placeName = "";
    /** Unix seconds when the data was fetched. */
    public long fetchedAt;
    public final Current current = new Current();
    public final List<Day> days = new ArrayList<>();
    public final List<Hour> hours = new ArrayList<>();
}

// Xiaomi condition numbers from Gadgetbridge (AGPL-3.0):
//   app/src/main/java/nodomain/freeyourgadget/gadgetbridge/devices/xiaomi/XiaomiWeatherConditions.java
// Upstream commit e5507037086e5dd7388a47f731f8ed80f03a1823 (2026-11-29).
// The WMO (Open-Meteo) mapping below is ours.
package tw.bandlink.weather;

/** WMO weather codes (as used by Open-Meteo) to the band's condition icons, plus labels. */
public final class WeatherCodes {
    // Xiaomi band condition codes (only the ones we map to).
    static final int CLEAR_SKY = 0;
    static final int CLOUDY = 1;
    static final int OVERCAST = 2;
    static final int SHOWER = 3;
    static final int THUNDERSTORM = 4;
    static final int LIGHT_RAIN = 7;
    static final int MODERATE_RAIN = 8;
    static final int HEAVY_RAINFALL = 9;
    static final int RAINSTORM = 10;
    static final int SNOW_SHOWERS = 13;
    static final int LIGHT_SNOW = 14;
    static final int MODERATE_SNOW = 15;
    static final int HEAVY_SNOW = 16;
    static final int MIST = 18;
    static final int FREEZING_RAIN = 19;

    private WeatherCodes() {
    }

    /** Band condition code (0..33) for a WMO code. Unknown codes fall back to cloudy. */
    public static int toXiaomi(final int wmo) {
        switch (wmo) {
            case 0:
                return CLEAR_SKY;
            case 1:
            case 2:
                return CLOUDY;
            case 3:
                return OVERCAST;
            case 45:
            case 48:
                return MIST;
            case 51:
            case 53:
            case 55:
            case 61:
                return LIGHT_RAIN;
            case 56:
            case 57:
            case 66:
            case 67:
                return FREEZING_RAIN;
            case 63:
            case 81:
                return MODERATE_RAIN;
            case 65:
                return HEAVY_RAINFALL;
            case 80:
                return SHOWER;
            case 82:
                return RAINSTORM;
            case 71:
            case 77:
                return LIGHT_SNOW;
            case 73:
                return MODERATE_SNOW;
            case 75:
            case 86:
                return HEAVY_SNOW;
            case 85:
                return SNOW_SHOWERS;
            case 95:
            case 96:
            case 99:
                return THUNDERSTORM;
            default:
                return CLOUDY;
        }
    }

    /** Short Chinese label for the app UI. */
    public static String label(final int wmo) {
        switch (wmo) {
            case 0: return "晴";
            case 1: return "晴時多雲";
            case 2: return "多雲";
            case 3: return "陰";
            case 45:
            case 48: return "霧";
            case 51:
            case 53:
            case 55: return "毛毛雨";
            case 56:
            case 57:
            case 66:
            case 67: return "凍雨";
            case 61: return "小雨";
            case 63: return "中雨";
            case 65: return "大雨";
            case 71:
            case 77: return "小雪";
            case 73: return "中雪";
            case 75: return "大雪";
            case 80:
            case 81: return "陣雨";
            case 82: return "豪雨";
            case 85:
            case 86: return "陣雪";
            case 95: return "雷雨";
            case 96:
            case 99: return "雷雨冰雹";
            default: return "—";
        }
    }

    /** Beaufort scale from km/h. */
    public static int beaufort(final double kmh) {
        final double[] limits = {1, 6, 12, 20, 29, 39, 50, 62, 75, 89, 103, 118};
        for (int i = 0; i < limits.length; i++) {
            if (kmh < limits[i]) {
                return i;
            }
        }
        return 12;
    }
}

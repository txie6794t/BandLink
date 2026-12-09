package tw.bandlink.weather;

/**
 * Turns a reverse-geocoded address into a short city/county name: 臺北市 -> 台北, 雲林縣 -> 雲林,
 * 大阪府 -> 大阪, 釜山廣域市 -> 釜山. Pure Java so it can be unit tested.
 */
public final class CityName {
    private static final String[] SUFFIXES = {
            "特別自治市", "特別自治道", "廣域市", "广域市", "特別市", "特别市", "自治區", "自治区",
            "광역시", "특별시", "市", "縣", "县", "府", "都", "省",
    };

    private CityName() {
    }

    /**
     * @param country   ISO country code (may be null)
     * @param admin     admin area (TW: city/county, JP: prefecture, KR: metropolitan city/province, CN: province)
     * @param subAdmin  sub-admin area
     * @param locality  locality (city or district)
     */
    public static String pick(final String country, final String admin, final String subAdmin, final String locality) {
        final String cc = country == null ? "" : country.toUpperCase(java.util.Locale.ROOT);
        String raw;
        if (cc.equals("TW")) {
            // Old addresses can say 臺灣省 as the admin area; the county is then one level down.
            raw = isProvince(admin) ? first(subAdmin, locality, admin) : first(admin, subAdmin, locality);
        } else if (cc.equals("JP") || cc.equals("KR")) {
            raw = first(admin, locality, subAdmin);
        } else {
            raw = first(locality, subAdmin, admin);
        }
        return simplify(raw);
    }

    public static String simplify(final String name) {
        if (name == null) {
            return "";
        }
        String s = name.trim().replace('臺', '台');
        for (final String suf : SUFFIXES) {
            if (s.endsWith(suf) && s.length() - suf.length() >= 2) {
                s = s.substring(0, s.length() - suf.length());
                break;
            }
        }
        return s;
    }

    private static boolean isProvince(final String s) {
        return s != null && (s.endsWith("省") || s.equalsIgnoreCase("Taiwan Province"));
    }

    private static String first(final String... v) {
        for (final String s : v) {
            if (s != null && !s.trim().isEmpty()) {
                return s;
            }
        }
        return "";
    }
}

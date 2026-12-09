package tw.bandlink.features;

import java.util.Calendar;

import tw.bandlink.BandPrefs;

/**
 * Estimated heart-rate thresholds from the profile's birthday, the way the band's own zones are laid out:
 * maximum 220 - age, aerobic from 70 % of it, anaerobic from 80 %. An estimate, not a lab measurement.
 */
public final class HeartZones {
    /** Placeholders in the Words face's zone lights (tools/watchface/faces6.py), swapped before install. */
    public static final int AEROBIC_PLACEHOLDER = 60001;
    public static final int ANAEROBIC_PLACEHOLDER = 60002;

    private HeartZones() {
    }

    public static int age(final BandPrefs p) {
        final Calendar now = Calendar.getInstance();
        int age = now.get(Calendar.YEAR) - p.getInt(BandPrefs.BIRTH_YEAR);
        final int month = now.get(Calendar.MONTH) + 1;
        if (month < p.getInt(BandPrefs.BIRTH_MONTH)
                || (month == p.getInt(BandPrefs.BIRTH_MONTH) && now.get(Calendar.DAY_OF_MONTH) < p.getInt(BandPrefs.BIRTH_DAY))) {
            age--;
        }
        return Math.max(10, Math.min(100, age));
    }

    public static int max(final int age) {
        return 220 - age;
    }

    public static int aerobic(final int age) {
        return Math.round(max(age) * 0.7f);
    }

    public static int anaerobic(final int age) {
        return Math.round(max(age) * 0.8f);
    }
}

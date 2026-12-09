package tw.bandlink.notify;

import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;

import tw.bandlink.BandPrefs;

/** Which apps' notifications go to the band. */
public final class NotifyPrefs {
    public static final String ENABLED = "notify_enabled";
    public static final String ONLY_LOCKED = "notify_only_locked";
    /** Per app: "notify_app_<package>" true/false. Apps never set use the default. */
    private static final String APP = "notify_app_";
    /** Default for apps the user has not touched. */
    public static final String DEFAULT_ON = "notify_default_on";

    private NotifyPrefs() {
    }

    public static boolean isAppOn(final BandPrefs p, final String pkg) {
        return p.getBool(APP + pkg, p.getBool(DEFAULT_ON, false) || isCommon(pkg));
    }

    public static void setApp(final BandPrefs p, final String pkg, final boolean on) {
        p.putBool(APP + pkg, on);
    }

    /** Messaging and calls are on unless the user turns them off. */
    public static boolean isCommon(final String pkg) {
        return pkg.equals("jp.naver.line.android") || pkg.equals("com.facebook.orca") || pkg.equals("com.whatsapp")
                || pkg.equals("org.telegram.messenger") || pkg.equals("com.instagram.android")
                || pkg.equals("com.google.android.dialer") || pkg.equals("com.samsung.android.dialer")
                || pkg.equals("com.samsung.android.messaging") || pkg.equals("com.google.android.apps.messaging")
                || pkg.equals("com.google.android.gm") || pkg.equals("com.discord");
    }

    public static boolean hasAccess(final Context c) {
        final String flat = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        final ComponentName me = new ComponentName(c, NotificationForwarder.class);
        return flat != null && flat.contains(me.flattenToString());
    }
}

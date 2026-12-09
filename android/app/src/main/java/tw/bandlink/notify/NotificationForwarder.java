package tw.bandlink.notify;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.HashMap;
import java.util.Map;

import tw.bandlink.BandApp;
import tw.bandlink.BandPrefs;
import tw.bandlink.features.NotificationFeature;

/**
 * Reads the phone's notifications (the user grants "notification access") and forwards the ones
 * from chosen apps to the band.
 */
public class NotificationForwarder extends NotificationListenerService implements NotificationFeature.PhoneSide {
    /** Same text from the same app within this window is not sent twice (chat apps re-post). */
    private static final long DUPLICATE_MS = 5_000;

    private final Map<String, Long> recent = new HashMap<>();
    private final Map<String, Integer> idByKey = new HashMap<>();

    @Override
    public void onListenerConnected() {
        BandApp.of(this).notifications().setPhoneSide(this);
    }

    @Override
    public void onListenerDisconnected() {
        BandApp.of(this).notifications().setPhoneSide(null);
    }

    @Override
    public void onNotificationPosted(final StatusBarNotification sbn) {
        final BandApp app = BandApp.of(this);
        final BandPrefs p = app.band().prefs();
        if (!p.getBool(NotifyPrefs.ENABLED, true) || sbn.getPackageName().equals(getPackageName())) {
            return;
        }
        if (!NotifyPrefs.isAppOn(p, sbn.getPackageName())) {
            return;
        }
        final Notification n = sbn.getNotification();
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0 || (sbn.isOngoing() && !Notification.CATEGORY_CALL.equals(n.category))) {
            return;
        }
        if (p.getBool(NotifyPrefs.ONLY_LOCKED, false)) {
            final android.app.KeyguardManager km = getSystemService(android.app.KeyguardManager.class);
            if (km != null && !km.isKeyguardLocked()) {
                return;
            }
        }
        final Bundle ex = n.extras;
        String title = str(ex.getCharSequence(Notification.EXTRA_TITLE));
        String body = str(ex.getCharSequence(Notification.EXTRA_BIG_TEXT));
        if (body.isEmpty()) {
            body = str(ex.getCharSequence(Notification.EXTRA_TEXT));
        }
        final CharSequence[] lines = ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        if (body.isEmpty() && lines != null && lines.length > 0) {
            body = str(lines[lines.length - 1]);
        }
        if (title.isEmpty() && body.isEmpty()) {
            return;
        }
        if (body.length() > 400) {
            body = body.substring(0, 400) + "…";
        }
        final String sig = sbn.getPackageName() + "|" + title + "|" + body;
        final long now = System.currentTimeMillis();
        final Long prev = recent.get(sig);
        if (prev != null && now - prev < DUPLICATE_MS) {
            return;
        }
        recent.put(sig, now);
        if (recent.size() > 200) {
            recent.clear();
        }
        final int id = sbn.getKey().hashCode() & 0x7fffffff;
        idByKey.put(sbn.getKey(), id);
        app.notifications().send(id, sbn.getPackageName(), appLabel(this, sbn.getPackageName()), title, body,
                sbn.getPostTime(), sbn.getKey());
    }

    @Override
    public void onNotificationRemoved(final StatusBarNotification sbn) {
        final Integer id = idByKey.remove(sbn.getKey());
        if (id != null) {
            BandApp.of(this).notifications().removed(id);
        }
    }

    @Override
    public void dismissOnPhone(final String key) {
        try {
            idByKey.remove(key);
            cancelNotification(key);
        } catch (final RuntimeException ignored) {
            // listener not bound right now
        }
    }

    @Override
    public void openOnPhone(final String key) {
        try {
            for (final StatusBarNotification s : getActiveNotifications(new String[]{key})) {
                final PendingIntent pi = s.getNotification().contentIntent;
                if (pi != null) {
                    pi.send();
                }
            }
        } catch (final RuntimeException | PendingIntent.CanceledException ignored) {
            // gone already
        }
    }

    static String str(final CharSequence c) {
        return c == null ? "" : c.toString().trim();
    }

    public static String appLabel(final Context c, final String pkg) {
        try {
            final PackageManager pm = c.getPackageManager();
            final ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(ai).toString();
        } catch (final PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }
}

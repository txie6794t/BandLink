// Message shapes ported from Gadgetbridge (AGPL-3.0):
//   service/devices/xiaomi/services/XiaomiNotificationService.java (send 7/0, dismiss 7/1,
//   open on phone 7/8, screen on 7/6-7)
// Upstream commit e5507037086e5dd7388a47f731f8ed80f03a1823 (2026-11-29).
// Upstream copyright:
//   Copyright (C) 2023-2024 Andreas Shimokawa, José Rebelo
//   Part of Gadgetbridge, licensed under the GNU AGPL v3 or later (see LICENSE).
package tw.bandlink.features;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import tw.bandlink.BandManager;
import tw.bandlink.proto.xiaomi.Notification;
import tw.bandlink.proto.xiaomi.Notification2;
import tw.bandlink.proto.xiaomi.Notification3;
import tw.bandlink.proto.xiaomi.NotificationDismiss;
import tw.bandlink.proto.xiaomi.NotificationId;
import tw.bandlink.proto.xiaomi.XiaomiProto;

/** Phone notifications to the band (type 7), and the band's dismiss / open-on-phone back. */
public final class NotificationFeature implements BandManager.Feature {
    public static final int TYPE = 7;
    public static final int CMD_SEND = 0;
    public static final int CMD_DISMISS = 1;
    public static final int CMD_OPEN_ON_PHONE = 8;

    /** Things the band asks the phone to do with a notification. */
    public interface PhoneSide {
        void dismissOnPhone(String key);

        void openOnPhone(String key);
    }

    private final BandManager band;
    private final Map<Integer, String[]> sent = new LinkedHashMap<Integer, String[]>(64, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(final Map.Entry<Integer, String[]> eldest) {
            return size() > 128;
        }
    };
    private PhoneSide phone;
    private int forwarded = 0;
    private String last = "";

    public NotificationFeature(final BandManager band) {
        this.band = band;
    }

    public void setPhoneSide(final PhoneSide p) {
        phone = p;
    }

    public int forwardedCount() {
        return forwarded;
    }

    public String lastForwarded() {
        return last;
    }

    /** @return false when the band is not connected */
    public boolean send(final int id, final String pkg, final String appName, final String title,
                        final String body, final long when, final String key) {
        if (!band.isConnected()) {
            return false;
        }
        final Notification3.Builder n = Notification3.newBuilder()
                .setId(id)
                .setUnknown4("")
                .setTimestamp(new SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.ROOT).format(new Date(when)))
                .setPackage(pkg)
                .setAppName(appName == null || appName.isEmpty() ? "App" : appName)
                // the band shows nothing without a body, so both are always sent
                .setTitle(title == null ? "" : title)
                .setBody(body == null ? "" : body);
        if (key != null) {
            n.setKey(key).setOpenOnPhone(true);
        }
        sent.put(id, new String[]{pkg, key});
        band.send(XiaomiProto.Command.newBuilder().setType(TYPE).setSubtype(CMD_SEND)
                .setNotification(Notification.newBuilder().setNotification2(Notification2.newBuilder().setNotification3(n)))
                .build());
        forwarded++;
        last = (appName == null ? pkg : appName) + "：" + (title == null ? "" : title);
        band.log("通知 → 手環：" + last);
        band.notifyObservers();
        return true;
    }

    /** The phone removed a notification we forwarded: remove it on the band too. */
    public void removed(final int id) {
        final String[] s = sent.remove(id);
        if (s == null || !band.isConnected()) {
            return;
        }
        final NotificationId.Builder nid = NotificationId.newBuilder().setId(id).setPackage(s[0]);
        if (s[1] != null) {
            nid.setKey(s[1]);
        }
        band.send(XiaomiProto.Command.newBuilder().setType(TYPE).setSubtype(CMD_DISMISS)
                .setNotification(Notification.newBuilder().setNotificationDismiss(
                        NotificationDismiss.newBuilder().addNotificationId(nid)))
                .build());
    }

    @Override
    public boolean handles(final int commandType) {
        return commandType == TYPE;
    }

    @Override
    public void onConnected() {
    }

    @Override
    public void onCommand(final XiaomiProto.Command cmd) {
        if (!cmd.hasNotification()) {
            return;
        }
        switch (cmd.getSubtype()) {
            case CMD_DISMISS:
                for (final NotificationId nid : cmd.getNotification().getNotificationDismiss().getNotificationIdList()) {
                    final String[] s = sent.remove(nid.getId());
                    final String key = s != null && s[1] != null ? s[1] : nid.getKey();
                    band.log("手環清掉通知 " + nid.getId());
                    if (phone != null && key != null && !key.isEmpty()) {
                        phone.dismissOnPhone(key);
                    }
                }
                break;
            case CMD_OPEN_ON_PHONE: {
                final NotificationId nid = cmd.getNotification().getOpenOnPhone();
                final String[] s = sent.get(nid.getId());
                final String key = s != null && s[1] != null ? s[1] : nid.getKey();
                band.log("手環要求在手機開啟通知 " + nid.getId());
                if (phone != null && key != null && !key.isEmpty()) {
                    phone.openOnPhone(key);
                }
                break;
            }
            default:
                break;
        }
    }

    @Override
    public void onDisconnected() {
    }
}

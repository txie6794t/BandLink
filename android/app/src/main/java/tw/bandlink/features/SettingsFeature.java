// Command numbers and message shapes ported from Gadgetbridge (AGPL-3.0):
//   service/devices/xiaomi/services/XiaomiSystemService.java (display items, widgets, workout
//     types, camera, find device, DND, language, wear mode)
//   service/devices/xiaomi/services/XiaomiHealthService.java (user info, SpO2, heart rate,
//     standing reminder, stress, goal notification)
//   devices/xiaomi/XiaomiWidgetManager.java (widget screen ids, isFullList, layouts)
// Upstream commit e5507037086e5dd7388a47f731f8ed80f03a1823 (2026-11-29).
// Changes: every health setting is a read-modify-write of the band's own last answer (toBuilder),
// so fields we do not show are sent back unchanged; after each set the value is read again.
// Upstream copyright:
//   Copyright (C) 2023-2024 Andreas Shimokawa, José Rebelo, LuK1337, Yoran Vulker
//   Copyright (C) 2023-2024 José Rebelo, Yoran Vulker
//   Copyright (C) 2023-2024 José Rebelo
//   Part of Gadgetbridge, licensed under the GNU AGPL v3 or later (see LICENSE).
package tw.bandlink.features;

import android.media.AudioAttributes;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import tw.bandlink.BandManager;
import tw.bandlink.BandPrefs;
import tw.bandlink.proto.xiaomi.GoalNotification;
import tw.bandlink.proto.xiaomi.Health;
import tw.bandlink.proto.xiaomi.HeartRate;
import tw.bandlink.proto.xiaomi.SpO2;
import tw.bandlink.proto.xiaomi.StandingReminder;
import tw.bandlink.proto.xiaomi.Stress;
import tw.bandlink.proto.xiaomi.UserInfo;
import tw.bandlink.proto.xiaomi.XiaomiProto;
import tw.bandlink.proto.xiaomi.XiaomiSystem;
import tw.bandlink.xiaomi.HealthCommands;
import tw.bandlink.xiaomi.SystemCommands;

/** Band-side settings: menu, widget screens, sport list, health monitoring, profile, misc. */
public final class SettingsFeature implements BandManager.Feature {
    // system (type 2)
    public static final int SYS_LANGUAGE = 6;
    public static final int SYS_CAMERA_GET = 7;
    public static final int SYS_CAMERA_SET = 8;
    public static final int SYS_MISC_SET = 15;
    public static final int SYS_FIND_PHONE = 17;
    public static final int SYS_FIND_BAND = 18;
    public static final int SYS_DND_SET = 23;
    public static final int SYS_DISPLAY_ITEMS_GET = 29;
    public static final int SYS_DISPLAY_ITEMS_SET = 30;
    public static final int SYS_WORKOUT_TYPES_GET = 39;
    public static final int SYS_MISC_FROM_BAND = 42;
    public static final int SYS_WIDGETS_GET = 51;
    public static final int SYS_WIDGETS_SET = 52;
    public static final int SYS_WIDGET_PARTS_GET = 53;

    // health (type 8)
    public static final int H_USER_INFO = 0;
    public static final int H_SPO2_GET = 8;
    public static final int H_SPO2_SET = 9;
    public static final int H_HR_GET = 10;
    public static final int H_HR_SET = 11;
    public static final int H_STANDING_GET = 12;
    public static final int H_STANDING_SET = 13;
    public static final int H_STRESS_GET = 14;
    public static final int H_STRESS_SET = 15;
    public static final int H_GOAL_NOTIF_GET = 21;
    public static final int H_GOAL_NOTIF_SET = 22;

    /** Widget screen layouts (WidgetScreen.layout) and widget part sizes (WidgetPart.type). */
    public static final int LAYOUT_TWO_SMALL = 256;
    public static final int LAYOUT_ONE_TALL = 512;
    public static final int PART_SMALL = 1;
    public static final int PART_WIDE = 2;
    public static final int PART_TALL = 3;

    private static final long REREAD_MS = 600;

    private final BandManager band;
    private final Handler main = new Handler(Looper.getMainLooper());

    private XiaomiSystem.DisplayItems displayItems;
    private XiaomiSystem.WidgetScreens widgetScreens;
    private XiaomiSystem.WidgetParts widgetParts;
    private final List<Integer> workoutTypes = new ArrayList<>();
    private boolean workoutTypesLoaded = false;
    private Boolean camera;
    private Integer wearMode;
    private HeartRate heartRate;
    private SpO2 spo2;
    private StandingReminder standing;
    private Stress stress;
    private GoalNotification goalNotification;
    private boolean findingBand = false;
    private Ringtone ringing;
    private String lastResult = "";

    public SettingsFeature(final BandManager band) {
        this.band = band;
    }

    // ------------------------------------------------------------------ state

    public XiaomiSystem.DisplayItems displayItems() {
        return displayItems;
    }

    public XiaomiSystem.WidgetScreens widgetScreens() {
        return widgetScreens;
    }

    public XiaomiSystem.WidgetParts widgetParts() {
        return widgetParts;
    }

    public List<Integer> workoutTypes() {
        return Collections.unmodifiableList(workoutTypes);
    }

    public boolean workoutTypesLoaded() {
        return workoutTypesLoaded;
    }

    public Boolean camera() {
        return camera;
    }

    public Integer wearMode() {
        return wearMode;
    }

    public HeartRate heartRate() {
        return heartRate;
    }

    public SpO2 spo2() {
        return spo2;
    }

    public StandingReminder standing() {
        return standing;
    }

    public Stress stress() {
        return stress;
    }

    public GoalNotification goalNotification() {
        return goalNotification;
    }

    public boolean findingBand() {
        return findingBand;
    }

    public boolean phoneRinging() {
        return ringing != null && ringing.isPlaying();
    }

    /** Last set acknowledgement, for the UI footer. */
    public String lastResult() {
        return lastResult;
    }

    /** Ask the band for everything again. */
    public void refreshAll() {
        if (!band.isConnected()) {
            return;
        }
        for (final int sub : new int[]{SYS_DISPLAY_ITEMS_GET, SYS_WIDGETS_GET, SYS_WIDGET_PARTS_GET,
                SYS_WORKOUT_TYPES_GET, SYS_CAMERA_GET}) {
            band.send(SystemCommands.simple(SystemCommands.TYPE, sub));
        }
        for (final int sub : new int[]{H_HR_GET, H_SPO2_GET, H_STANDING_GET, H_STRESS_GET, H_GOAL_NOTIF_GET}) {
            band.send(SystemCommands.simple(HealthCommands.TYPE, sub));
        }
    }

    // ------------------------------------------------------------------ system setters

    /**
     * Band menu: {@code order} lists item codes top to bottom with their on/off state. The settings
     * item is always kept on (the band needs it). Unknown codes are skipped.
     */
    public void setDisplayItems(final List<String> codes, final List<Boolean> enabled) {
        if (displayItems == null) {
            return;
        }
        final XiaomiSystem.DisplayItems.Builder out = XiaomiSystem.DisplayItems.newBuilder();
        // enabled items first, in the chosen order, then the disabled ones (same as GB)
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < codes.size(); i++) {
                final XiaomiSystem.DisplayItem orig = findItem(codes.get(i));
                if (orig == null) {
                    continue;
                }
                final boolean on = enabled.get(i) || orig.getIsSettings() == 1;
                if ((pass == 0) != on) {
                    continue;
                }
                final XiaomiSystem.DisplayItem.Builder b = orig.toBuilder().setUnknown5(1);
                if (on) {
                    b.clearDisabled();
                } else {
                    b.setDisabled(true).clearInMoreSection();
                }
                out.addDisplayItem(b);
            }
        }
        sendSystem(SYS_DISPLAY_ITEMS_SET, XiaomiSystem.System.newBuilder().setDisplayItems(out), "主選單");
        displayItems = out.build();
        rereadLater(SystemCommands.TYPE, SYS_DISPLAY_ITEMS_GET);
    }

    private XiaomiSystem.DisplayItem findItem(final String code) {
        for (final XiaomiSystem.DisplayItem d : displayItems.getDisplayItemList()) {
            if (d.getCode().equals(code)) {
                return d;
            }
        }
        return null;
    }

    /** Replace the whole widget screen list; ids are renumbered from 1 in list order. */
    public void setWidgetScreens(final List<XiaomiSystem.WidgetScreen> screens) {
        if (widgetScreens == null) {
            return;
        }
        final XiaomiSystem.WidgetScreens.Builder b = widgetScreens.toBuilder().clearWidgetScreen();
        int id = 1;
        for (final XiaomiSystem.WidgetScreen s : screens) {
            b.addWidgetScreen(s.toBuilder().setId(id++));
        }
        b.setIsFullList(1);
        sendSystem(SYS_WIDGETS_SET, XiaomiSystem.System.newBuilder().setWidgetScreens(b), "小工具頁");
        widgetScreens = b.build();
        rereadLater(SystemCommands.TYPE, SYS_WIDGETS_GET);
    }

    /** Parts of one size the band offers for widget screens. */
    public List<XiaomiSystem.WidgetPart> partsOfType(final int type) {
        final List<XiaomiSystem.WidgetPart> out = new ArrayList<>();
        if (widgetParts != null) {
            for (final XiaomiSystem.WidgetPart p : widgetParts.getWidgetPartList()) {
                if (p.getType() == type) {
                    out.add(p);
                }
            }
        }
        return out;
    }

    public void setCamera(final boolean on) {
        sendSystem(SYS_CAMERA_SET, XiaomiSystem.System.newBuilder()
                .setCamera(XiaomiSystem.Camera.newBuilder().setEnabled(on)), "相機遙控");
        camera = on;
        rereadLater(SystemCommands.TYPE, SYS_CAMERA_GET);
    }

    /** Make the band vibrate (start) or stop. */
    public void findBand(final boolean start) {
        sendSystem(SYS_FIND_BAND, XiaomiSystem.System.newBuilder().setFindDevice(start ? 0 : 1), null);
        findingBand = start;
        band.notifyObservers();
    }

    /** Do-not-disturb right now (on/off). */
    public void setDnd(final boolean on) {
        sendSystem(SYS_DND_SET, XiaomiSystem.System.newBuilder()
                .setDndStatus(XiaomiSystem.DoNotDisturb.newBuilder().setStatus(on ? 0 : 2)), "勿擾");
    }

    /** Band language, e.g. "zh_tw", "en_us". */
    public void setLanguage(final String code) {
        sendSystem(SYS_LANGUAGE, XiaomiSystem.System.newBuilder()
                .setLanguage(XiaomiSystem.Language.newBuilder().setCode(code.toLowerCase(Locale.ROOT))), "語言");
    }

    /** 0 wrist, 1 pebble (clip), 2 necklace. */
    public void setWearMode(final int mode) {
        sendSystem(SYS_MISC_SET, XiaomiSystem.System.newBuilder().setMiscSettingSet(
                XiaomiSystem.MiscSettingSet.newBuilder().setWearingMode(
                        XiaomiSystem.WearingMode.newBuilder().setMode(mode))), "佩戴方式");
        wearMode = mode;
    }

    /** Light the screen when a notification arrives. */
    public void setNotificationWake(final boolean wake) {
        sendSystem(SYS_MISC_SET, XiaomiSystem.System.newBuilder().setMiscSettingSet(
                XiaomiSystem.MiscSettingSet.newBuilder().setMiscNotificationSettings(
                        XiaomiSystem.MiscNotificationSettings.newBuilder().setWakeScreen(wake ? 1 : 2))), "通知亮屏");
        band.prefs().putBool("notif_wake", wake);
    }

    public void stopPhoneRinging() {
        if (ringing != null) {
            ringing.stop();
            ringing = null;
        }
        if (band.isConnected()) {
            // tell the band the phone was found (GB onFindPhone(false))
            sendSystem(SYS_FIND_PHONE, XiaomiSystem.System.newBuilder().setFindDevice(1), null);
        }
        band.notifyObservers();
    }

    // ------------------------------------------------------------------ health setters

    public void setHeartRate(final HeartRate hr) {
        sendHealth(H_HR_SET, Health.newBuilder().setHeartRate(hr), "心率監測");
        heartRate = hr;
        rereadLater(HealthCommands.TYPE, H_HR_GET);
    }

    public void setSpo2(final SpO2 s) {
        sendHealth(H_SPO2_SET, Health.newBuilder().setSpo2(s), "血氧監測");
        spo2 = s;
        rereadLater(HealthCommands.TYPE, H_SPO2_GET);
    }

    public void setStanding(final StandingReminder s) {
        sendHealth(H_STANDING_SET, Health.newBuilder().setStandingReminder(s), "久坐提醒");
        standing = s;
        rereadLater(HealthCommands.TYPE, H_STANDING_GET);
    }

    public void setStress(final Stress s) {
        sendHealth(H_STRESS_SET, Health.newBuilder().setStress(s), "壓力監測");
        stress = s;
        rereadLater(HealthCommands.TYPE, H_STRESS_GET);
    }

    public void setGoalNotification(final boolean on) {
        final GoalNotification.Builder b = goalNotification != null ? goalNotification.toBuilder()
                : GoalNotification.newBuilder().setUnknown2(1);
        final GoalNotification g = b.setEnabled(on).build();
        sendHealth(H_GOAL_NOTIF_SET, Health.newBuilder().setGoalNotification(g), "達標提醒");
        goalNotification = g;
        rereadLater(HealthCommands.TYPE, H_GOAL_NOTIF_GET);
    }

    /** Send the profile and goals stored in the app (the band cannot report them back). */
    public void pushUserInfo() {
        final BandPrefs p = band.prefs();
        final int year = p.getInt(BandPrefs.BIRTH_YEAR);
        final int age = Math.max(10, java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) - year);
        int maxHr = (int) Math.round(age <= 40 ? 220 - age : 207 - 0.7 * age);
        if (maxHr < 100 || maxHr > 220) {
            maxHr = 175;
        }
        final UserInfo u = UserInfo.newBuilder()
                .setHeight(p.getInt(BandPrefs.HEIGHT))
                .setWeight(p.getInt(BandPrefs.WEIGHT))
                .setBirthday(year * 10000 + p.getInt(BandPrefs.BIRTH_MONTH) * 100 + p.getInt(BandPrefs.BIRTH_DAY))
                .setGender(p.getInt(BandPrefs.GENDER))
                .setMaxHeartRate(maxHr)
                .setGoalCalories(p.getInt(BandPrefs.GOAL_CALORIES))
                .setGoalSteps(p.getInt(BandPrefs.GOAL_STEPS))
                .setGoalStanding(p.getInt(BandPrefs.GOAL_STANDING))
                .setGoalMoving(p.getInt(BandPrefs.GOAL_MOVING))
                .build();
        sendHealth(H_USER_INFO, Health.newBuilder().setUserInfo(u), "個人資料與目標");
    }

    // ------------------------------------------------------------------ plumbing

    private void sendSystem(final int sub, final XiaomiSystem.System.Builder sys, final String what) {
        if (!band.isConnected()) {
            return;
        }
        band.send(XiaomiProto.Command.newBuilder().setType(SystemCommands.TYPE).setSubtype(sub).setSystem(sys).build());
        if (what != null) {
            band.log("設定：" + what);
            lastResult = "已送出：" + what;
        }
        band.notifyObservers();
    }

    private void sendHealth(final int sub, final Health.Builder h, final String what) {
        if (!band.isConnected()) {
            return;
        }
        band.send(XiaomiProto.Command.newBuilder().setType(HealthCommands.TYPE).setSubtype(sub).setHealth(h).build());
        band.log("設定：" + what);
        lastResult = "已送出：" + what;
        band.notifyObservers();
    }

    private void rereadLater(final int type, final int sub) {
        main.postDelayed(() -> {
            if (band.isConnected()) {
                band.send(SystemCommands.simple(type, sub));
            }
        }, REREAD_MS);
    }

    // ------------------------------------------------------------------ Feature

    @Override
    public boolean handles(final int commandType) {
        return commandType == SystemCommands.TYPE || commandType == HealthCommands.TYPE;
    }

    @Override
    public void onConnected() {
        refreshAll();
    }

    @Override
    public void onCommand(final XiaomiProto.Command cmd) {
        if (cmd.getType() == SystemCommands.TYPE) {
            onSystem(cmd);
        } else {
            onHealth(cmd);
        }
    }

    private void onSystem(final XiaomiProto.Command cmd) {
        final XiaomiSystem.System s = cmd.getSystem();
        switch (cmd.getSubtype()) {
            case SYS_DISPLAY_ITEMS_GET:
                if (cmd.hasSystem() && s.hasDisplayItems()) {
                    displayItems = s.getDisplayItems();
                    final StringBuilder codes = new StringBuilder();
                    for (final XiaomiSystem.DisplayItem d : displayItems.getDisplayItemList()) {
                        codes.append(codes.length() > 0 ? ", " : "").append(d.getCode()).append('=').append(d.getName());
                    }
                    band.log("主選單：" + displayItems.getDisplayItemCount() + " 項（" + codes + "）");
                }
                break;
            case SYS_WIDGETS_GET:
                if (cmd.hasSystem() && s.hasWidgetScreens()) {
                    widgetScreens = s.getWidgetScreens();
                    band.log("小工具頁：" + widgetScreens.getWidgetScreenCount() + " 頁");
                }
                break;
            case SYS_WIDGET_PARTS_GET:
                if (cmd.hasSystem() && s.hasWidgetParts()) {
                    widgetParts = s.getWidgetParts();
                    band.log("可用小工具：" + widgetParts.getWidgetPartCount() + " 個");
                }
                break;
            case SYS_WORKOUT_TYPES_GET:
                if (cmd.hasSystem() && s.hasWorkoutTypes()) {
                    workoutTypes.clear();
                    for (final XiaomiSystem.WorkoutType t : s.getWorkoutTypes().getWorkoutTypeList()) {
                        workoutTypes.add(t.getType());
                    }
                    workoutTypesLoaded = true;
                    band.log("手環運動清單：" + workoutTypes.size() + " 種");
                }
                break;
            case SYS_CAMERA_GET:
                if (cmd.hasSystem() && s.hasCamera()) {
                    camera = s.getCamera().getEnabled();
                }
                break;
            case SYS_MISC_FROM_BAND:
                if (cmd.hasSystem() && s.hasMiscSettingSet() && s.getMiscSettingSet().hasWearingMode()) {
                    wearMode = s.getMiscSettingSet().getWearingMode().getMode();
                }
                break;
            case SYS_FIND_PHONE:
                if (cmd.hasSystem()) {
                    if (s.getFindDevice() == 0) {
                        ringPhone();
                    } else if (ringing != null) {
                        ringing.stop();
                        ringing = null;
                    }
                }
                break;
            case SYS_FIND_BAND:
                if (cmd.hasSystem() && s.getFindDevice() == 1) {
                    findingBand = false; // "found it" pressed on the band
                }
                break;
            case SYS_DISPLAY_ITEMS_SET:
            case SYS_WIDGETS_SET:
            case SYS_CAMERA_SET:
            case SYS_MISC_SET:
            case SYS_DND_SET:
            case SYS_LANGUAGE:
                ack(cmd);
                break;
            default:
                break;
        }
    }

    private void onHealth(final XiaomiProto.Command cmd) {
        final Health h = cmd.getHealth();
        switch (cmd.getSubtype()) {
            case H_HR_GET:
                if (cmd.hasHealth() && h.hasHeartRate()) {
                    heartRate = h.getHeartRate();
                }
                break;
            case H_SPO2_GET:
                if (cmd.hasHealth() && h.hasSpo2()) {
                    spo2 = h.getSpo2();
                }
                break;
            case H_STANDING_GET:
                if (cmd.hasHealth() && h.hasStandingReminder()) {
                    standing = h.getStandingReminder();
                }
                break;
            case H_STRESS_GET:
                if (cmd.hasHealth() && h.hasStress()) {
                    stress = h.getStress();
                }
                break;
            case H_GOAL_NOTIF_GET:
                if (cmd.hasHealth() && h.hasGoalNotification()) {
                    goalNotification = h.getGoalNotification();
                }
                break;
            case H_USER_INFO:
            case H_HR_SET:
            case H_SPO2_SET:
            case H_STANDING_SET:
            case H_STRESS_SET:
            case H_GOAL_NOTIF_SET:
                ack(cmd);
                break;
            default:
                break;
        }
    }

    private void ack(final XiaomiProto.Command cmd) {
        if (cmd.hasStatus()) {
            final boolean ok = cmd.getStatus() == 0;
            lastResult = ok ? "手環已套用" : "手環回應 status=" + cmd.getStatus();
            band.log("設定回應 " + cmd.getType() + "/" + cmd.getSubtype() + " status=" + cmd.getStatus());
        }
    }

    private void ringPhone() {
        band.log("手環在找手機");
        if (ringing != null && ringing.isPlaying()) {
            return;
        }
        Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (uri == null) {
            uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
        }
        ringing = RingtoneManager.getRingtone(band.context(), uri);
        if (ringing != null) {
            ringing.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
            ringing.play();
        }
        // stop on our own after 30 s
        main.postDelayed(() -> {
            if (ringing != null) {
                ringing.stop();
                ringing = null;
                band.notifyObservers();
            }
        }, 30_000);
    }

    @Override
    public void onDisconnected() {
        findingBand = false;
        main.removeCallbacksAndMessages(null);
        if (ringing != null) {
            ringing.stop();
            ringing = null;
        }
    }
}

package tw.bandlink;

import android.app.TimePickerDialog;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

import tw.bandlink.features.SettingsFeature;
import tw.bandlink.proto.xiaomi.AdvancedMonitoring;
import tw.bandlink.proto.xiaomi.HeartRate;
import tw.bandlink.proto.xiaomi.HeartRateAlarmLow;
import tw.bandlink.proto.xiaomi.RelaxReminder;
import tw.bandlink.proto.xiaomi.SpO2;
import tw.bandlink.proto.xiaomi.Spo2AlarmLow;
import tw.bandlink.proto.xiaomi.Spo2Mode;
import tw.bandlink.proto.xiaomi.StandingReminder;
import tw.bandlink.proto.xiaomi.Stress;
import tw.bandlink.proto.xiaomi.WearCommon;
import tw.bandlink.ui.Rows;
import tw.bandlink.ui.Ui;

/**
 * Health monitoring on the band. Each control changes only its own field of the band's last
 * answer and sends the whole message back; the band is then asked again so the screen shows
 * what it really stored.
 */
public class HealthSettingsActivity extends BaseActivity {
    private static final String[] HR_MODES = {"關閉", "智慧監測", "每 1 分鐘", "每 10 分鐘", "每 30 分鐘"};
    private static final int[] HR_MINUTES = {-1, 0, 1, 10, 30};
    private static final int[] HR_HIGH = {0, 100, 110, 120, 130, 140, 150};
    private static final int[] HR_LOW = {0, 40, 45, 50};
    private static final int[] SPO2_LOW = {0, 90, 85, 80};

    private LinearLayout hrBody;
    private LinearLayout spo2Body;
    private LinearLayout stressBody;
    private LinearLayout standBody;
    private LinearLayout goalBody;
    private TextView footer;
    private Object hrSeen;
    private Object spo2Seen;
    private Object stressSeen;
    private Object standSeen;
    private Object goalSeen;
    private boolean wasConnected;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final LinearLayout col = buildSubpage("健康監測");
        hrBody = section(col, "心率");
        spo2Body = section(col, "血氧");
        stressBody = section(col, "壓力");
        standBody = section(col, "久坐提醒");
        goalBody = section(col, "達標提醒");
        footer = Ui.text(this, "", 12, Ui.TEXT_FAINT);
        footer.setPadding(Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 6), 0);
        col.addView(footer);
    }

    private LinearLayout section(final LinearLayout col, final String title) {
        final LinearLayout card = Ui.card(this);
        card.addView(Ui.title(this, title));
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, Ui.dp(this, 4), 0, 0);
        card.addView(body);
        col.addView(card, Ui.stacked(this));
        return body;
    }

    private void waiting(final LinearLayout body) {
        body.removeAllViews();
        body.addView(Ui.subtitle(this, band.isConnected() ? "讀取中…" : "手環沒有連線"));
    }

    @Override
    public void onBandChanged() {
        if (hrBody == null) {
            return;
        }
        final SettingsFeature s = app.settings();
        footer.setText(band.isConnected() ? s.lastResult() : "");
        final boolean connChanged = wasConnected != band.isConnected();
        wasConnected = band.isConnected();
        if (connChanged || s.heartRate() != hrSeen) {
            hrSeen = s.heartRate();
            renderHeartRate(s);
        }
        if (connChanged || s.spo2() != spo2Seen) {
            spo2Seen = s.spo2();
            renderSpo2(s);
        }
        if (connChanged || s.stress() != stressSeen) {
            stressSeen = s.stress();
            renderStress(s);
        }
        if (connChanged || s.standing() != standSeen) {
            standSeen = s.standing();
            renderStanding(s);
        }
        if (connChanged || s.goalNotification() != goalSeen) {
            goalSeen = s.goalNotification();
            renderGoal(s);
        }
    }

    // ------------------------------------------------------------------ heart rate

    private void renderHeartRate(final SettingsFeature s) {
        final HeartRate hr = s.heartRate();
        if (hr == null || !band.isConnected()) {
            waiting(hrBody);
            return;
        }
        hrBody.removeAllViews();
        int mode = 0;
        if (!hr.getDisabled()) {
            mode = 1;
            for (int i = 2; i < HR_MINUTES.length; i++) {
                if (HR_MINUTES[i] == hr.getInterval()) {
                    mode = i;
                }
            }
        }
        hrBody.addView(Rows.choice(this, "全天心率", null, HR_MODES, mode, i -> {
            final HeartRate.Builder b = hr.toBuilder().setDisabled(i == 0);
            if (i > 0) {
                b.setInterval(HR_MINUTES[i]);
            }
            send(s, b);
        }));
        hrBody.addView(Rows.divider(this));
        hrBody.addView(Rows.choice(this, "心率過高提醒", null, labels(HR_HIGH, "bpm"),
                hr.getAlarmHighEnabled() ? indexOf(HR_HIGH, hr.getAlarmHighThreshold()) : 0, i -> {
                    final HeartRate.Builder b = hr.toBuilder().setAlarmHighEnabled(i > 0);
                    if (i > 0) {
                        b.setAlarmHighThreshold(HR_HIGH[i]);
                    }
                    send(s, b);
                }));
        hrBody.addView(Rows.divider(this));
        final HeartRateAlarmLow low = hr.getHeartRateAlarmLow();
        hrBody.addView(Rows.choice(this, "心率過低提醒", null, labels(HR_LOW, "bpm"),
                low.getAlarmLowEnabled() ? indexOf(HR_LOW, low.getAlarmLowThreshold()) : 0, i -> {
                    final HeartRateAlarmLow.Builder l = low.toBuilder().setAlarmLowEnabled(i > 0);
                    if (i > 0) {
                        l.setAlarmLowThreshold(HR_LOW[i]);
                    }
                    send(s, hr.toBuilder().setHeartRateAlarmLow(l));
                }));
        hrBody.addView(Rows.divider(this));
        hrBody.addView(Rows.toggle(this, "睡眠進階監測", null,
                hr.getAdvancedMonitoring().getEnabled(),
                on -> send(s, hr.toBuilder().setAdvancedMonitoring(AdvancedMonitoring.newBuilder().setEnabled(on)))));
        if (hr.getBreathingScore() != 0) {
            hrBody.addView(Rows.divider(this));
            hrBody.addView(Rows.toggle(this, "睡眠呼吸品質", null, hr.getBreathingScore() == 1,
                    on -> send(s, hr.toBuilder().setBreathingScore(on ? 1 : 2))));
        }
        if (hr.getIrregularRhythmAlert() != 0) {
            hrBody.addView(Rows.divider(this));
            hrBody.addView(Rows.toggle(this, "心律不整提醒", null, hr.getIrregularRhythmAlert() == 1,
                    on -> send(s, hr.toBuilder().setIrregularRhythmAlert(on ? 1 : 2))));
        }
        if (hr.getSleepRespiratoryRate() != 0) {
            hrBody.addView(Rows.divider(this));
            hrBody.addView(Rows.toggle(this, "睡眠呼吸頻率", null, hr.getSleepRespiratoryRate() == 1,
                    on -> send(s, hr.toBuilder().setSleepRespiratoryRate(on ? 1 : 2))));
        }
    }

    private void send(final SettingsFeature s, final HeartRate.Builder b) {
        if (!b.hasUnknown7()) {
            b.setUnknown7(1);
        }
        s.setHeartRate(b.build());
    }

    // ------------------------------------------------------------------ SpO2

    private void renderSpo2(final SettingsFeature s) {
        final SpO2 sp = s.spo2();
        if (sp == null || !band.isConnected()) {
            waiting(spo2Body);
            return;
        }
        spo2Body.removeAllViews();
        final boolean allDay = sp.getAllDayCapable() == 1;
        final String[] modes = allDay ? new String[]{"關閉", "只在睡眠時", "全天"} : new String[]{"關閉", "只在睡眠時"};
        int cur = sp.getMode().getNumber();
        if (cur >= modes.length) {
            cur = -1;
        }
        spo2Body.addView(Rows.choice(this, "血氧監測", null, modes, cur, i -> {
            final Spo2Mode m = Spo2Mode.forNumber(i);
            if (m != null) {
                s.setSpo2(sp.toBuilder().setMode(m).build());
            }
        }));
        spo2Body.addView(Rows.divider(this));
        final Spo2AlarmLow low = sp.getAlarmLow();
        spo2Body.addView(Rows.choice(this, "血氧過低提醒", null, labels(SPO2_LOW, "%"),
                low.getAlarmLowEnabled() ? indexOf(SPO2_LOW, low.getAlarmLowThreshold()) : 0, i -> {
                    final Spo2AlarmLow.Builder l = low.toBuilder().setAlarmLowEnabled(i > 0);
                    if (i > 0) {
                        l.setAlarmLowThreshold(SPO2_LOW[i]);
                    }
                    s.setSpo2(sp.toBuilder().setAlarmLow(l).build());
                }));
    }

    // ------------------------------------------------------------------ stress

    private void renderStress(final SettingsFeature s) {
        final Stress st = s.stress();
        if (st == null || !band.isConnected()) {
            waiting(stressBody);
            return;
        }
        stressBody.removeAllViews();
        stressBody.addView(Rows.toggle(this, "全天壓力監測", null, st.getAllDayTracking(),
                on -> s.setStress(st.toBuilder().setAllDayTracking(on).build())));
        stressBody.addView(Rows.divider(this));
        stressBody.addView(Rows.toggle(this, "放鬆提醒", null, st.getRelaxReminder().getEnabled(),
                on -> {
                    final RelaxReminder.Builder r = st.getRelaxReminder().toBuilder().setEnabled(on);
                    if (!r.hasUnknown2()) {
                        r.setUnknown2(0);
                    }
                    s.setStress(st.toBuilder().setRelaxReminder(r).build());
                }));
    }

    // ------------------------------------------------------------------ standing

    private void renderStanding(final SettingsFeature s) {
        final StandingReminder sr = s.standing();
        if (sr == null || !band.isConnected()) {
            waiting(standBody);
            return;
        }
        standBody.removeAllViews();
        standBody.addView(Rows.toggle(this, "久坐提醒", null, sr.getEnabled(),
                on -> s.setStanding(withTimes(sr.toBuilder().setEnabled(on), sr).build())));
        standBody.addView(Rows.divider(this));
        standBody.addView(Rows.action(this, "提醒時段", null,
                hm(sr.hasStart() ? sr.getStart() : null, 8, 0) + " – " + hm(sr.hasEnd() ? sr.getEnd() : null, 22, 0),
                v -> pickTime("開始", sr.hasStart() ? sr.getStart() : null, 8, start ->
                        pickTime("結束", sr.hasEnd() ? sr.getEnd() : null, 22, end ->
                                s.setStanding(withTimes(sr.toBuilder(), sr).setStart(start).setEnd(end).build())))));
        standBody.addView(Rows.divider(this));
        standBody.addView(Rows.toggle(this, "午休不提醒", hm(sr.hasDndStart() ? sr.getDndStart() : null, 12, 0)
                        + " – " + hm(sr.hasDndEnd() ? sr.getDndEnd() : null, 14, 0), sr.getDnd(),
                on -> s.setStanding(withTimes(sr.toBuilder().setDnd(on), sr).build())));
        if (sr.getDnd()) {
            standBody.addView(Rows.divider(this));
            standBody.addView(Rows.action(this, "午休時段", null, "修改",
                    v -> pickTime("午休開始", sr.hasDndStart() ? sr.getDndStart() : null, 12, start ->
                            pickTime("午休結束", sr.hasDndEnd() ? sr.getDndEnd() : null, 14, end ->
                                    s.setStanding(withTimes(sr.toBuilder(), sr).setDndStart(start).setDndEnd(end).build())))));
        }
    }

    /** GB always sends all four times; fill in defaults for any the band left out. */
    private static StandingReminder.Builder withTimes(final StandingReminder.Builder b, final StandingReminder sr) {
        if (!sr.hasStart()) {
            b.setStart(hmOf(8, 0));
        }
        if (!sr.hasEnd()) {
            b.setEnd(hmOf(22, 0));
        }
        if (!sr.hasDndStart()) {
            b.setDndStart(hmOf(12, 0));
        }
        if (!sr.hasDndEnd()) {
            b.setDndEnd(hmOf(14, 0));
        }
        return b;
    }

    private interface TimePick {
        void pick(WearCommon.HourMinute t);
    }

    private void pickTime(final String title, final WearCommon.HourMinute cur, final int defHour, final TimePick then) {
        final TimePickerDialog d = new TimePickerDialog(this, android.R.style.Theme_DeviceDefault_Dialog_Alert,
                (v, h, m) -> then.pick(hmOf(h, m)),
                cur != null ? cur.getHour() : defHour, cur != null ? cur.getMinute() : 0, true);
        d.setTitle(title);
        d.show();
    }

    private static WearCommon.HourMinute hmOf(final int h, final int m) {
        return WearCommon.HourMinute.newBuilder().setHour(h).setMinute(m).build();
    }

    private static String hm(final WearCommon.HourMinute t, final int h, final int m) {
        return t == null ? String.format(Locale.ROOT, "%02d:%02d", h, m)
                : String.format(Locale.ROOT, "%02d:%02d", t.getHour(), t.getMinute());
    }

    // ------------------------------------------------------------------ goal notification

    private void renderGoal(final SettingsFeature s) {
        if (s.goalNotification() == null || !band.isConnected()) {
            waiting(goalBody);
            return;
        }
        goalBody.removeAllViews();
        goalBody.addView(Rows.toggle(this, "達成目標時提醒", null,
                s.goalNotification().getEnabled(), s::setGoalNotification));
    }

    // ------------------------------------------------------------------ helpers

    private static String[] labels(final int[] values, final String unit) {
        final String[] out = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            out[i] = values[i] == 0 ? "關閉" : values[i] + " " + unit;
        }
        return out;
    }

    private static int indexOf(final int[] values, final int v) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == v) {
                return i;
            }
        }
        return -1;
    }
}

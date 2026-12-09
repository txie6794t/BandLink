package tw.bandlink;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import tw.bandlink.notify.NotifyPrefs;
import tw.bandlink.service.BandService;
import tw.bandlink.ui.Rows;
import tw.bandlink.ui.Ui;

/** Everything that keeps BandLink from being killed in the background, with one button per setting. */
public class BackgroundActivity extends BaseActivity {
    private LinearLayout body;
    private String sig = "";

    /** True when the app is exempt from battery optimisation ("不受限制" on Samsung). */
    public static boolean unrestricted(final Context c) {
        final PowerManager pm = c.getSystemService(PowerManager.class);
        return pm != null && pm.isIgnoringBatteryOptimizations(c.getPackageName());
    }

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final LinearLayout col = buildSubpage("背景常駐");
        final LinearLayout card = Ui.card(this);
        card.addView(Ui.title(this, "檢查清單"));
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        card.addView(body);
        col.addView(card, Ui.stacked(this));

        final LinearLayout tips = Ui.card(this);
        tips.addView(Ui.title(this, "Samsung 另外要做的"));
        final TextView t = Ui.text(this,
                "1. 設定 → 電池 → 背景使用限制：確認 BandLink 不在「休眠中的應用程式」與「深度休眠中的應用程式」，"
                        + "可以把它加進「永不休眠的應用程式」。\n"
                        + "2. 最近使用的 App 畫面 → 點 BandLink 圖示 → 「鎖定此應用程式」，清除全部時就不會被關掉。\n"
                        + "3. 通知列會一直有一則「BandLink」連線通知，這是 Android 規定的，不要把它關掉；"
                        + "嫌礙眼可以長按它，把「手環連線」類別設成靜音。",
                14, Ui.TEXT_DIM);
        t.setPadding(0, Ui.dp(this, 10), 0, 0);
        t.setLineSpacing(0, 1.3f);
        tips.addView(t);
        col.addView(tips, Ui.stacked(this));
    }

    @Override
    protected void onResume() {
        sig = "";
        super.onResume();
    }

    @Override
    public void onBandChanged() {
        if (body == null) {
            return;
        }
        final String s = unrestricted(this) + "|" + notifAllowed() + "|" + NotifyPrefs.hasAccess(this) + "|" + band.state();
        if (s.equals(sig)) {
            return;
        }
        sig = s;
        body.removeAllViews();
        final boolean battery = unrestricted(this);
        body.addView(Rows.action(this, "電池：不受限制", battery ? "已設定" : "現在會被省電模式暫停",
                battery ? "✓" : "設定", v -> askUnrestricted()));
        body.addView(Rows.divider(this));
        final boolean notif = notifAllowed();
        body.addView(Rows.action(this, "常駐通知", notif ? "已允許" : "還沒允許",
                notif ? "✓" : "允許", v -> openNotificationSettings()));
        body.addView(Rows.divider(this));
        final boolean access = NotifyPrefs.hasAccess(this);
        body.addView(Rows.action(this, "通知存取權", access ? "已允許" : "還沒允許",
                access ? "✓" : "設定", v -> startActivity(new Intent(this, NotificationSettingsActivity.class))));
        body.addView(Rows.divider(this));
        body.addView(Rows.action(this, "App 資訊頁", "Samsung 的「電池 → 不受限制」也在這裡", "打開",
                v -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())))));
        body.addView(Rows.divider(this));
        body.addView(Rows.action(this, "背景服務", null,
                "重新啟動", v -> {
                    BandService.start(this);
                    Toast.makeText(this, "已啟動背景服務", Toast.LENGTH_SHORT).show();
                }));
    }

    private boolean notifAllowed() {
        return Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    private void askUnrestricted() {
        if (unrestricted(this)) {
            return;
        }
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        } catch (final RuntimeException e) {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        }
    }

    private void openNotificationSettings() {
        if (Build.VERSION.SDK_INT >= 33 && !notifAllowed()) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
            return;
        }
        startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
    }

    @Override
    public void onRequestPermissionsResult(final int requestCode, final String[] permissions, final int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        sig = "";
        onBandChanged();
        BandService.start(this);
    }
}

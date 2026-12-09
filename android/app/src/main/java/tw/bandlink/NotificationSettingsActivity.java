package tw.bandlink;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import tw.bandlink.notify.NotifyPrefs;
import tw.bandlink.ui.Rows;
import tw.bandlink.ui.Ui;

/** Notification forwarding: access, master switch, which apps. */
public class NotificationSettingsActivity extends BaseActivity {
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout statusBody;
    private LinearLayout appsBody;
    private TextView appsSub;
    private String statusSig = "";

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final LinearLayout col = buildSubpage("通知轉發");
        final LinearLayout card = Ui.card(this);
        card.addView(Ui.title(this, "狀態"));
        statusBody = new LinearLayout(this);
        statusBody.setOrientation(LinearLayout.VERTICAL);
        card.addView(statusBody);
        col.addView(card, Ui.stacked(this));

        final LinearLayout apps = Ui.card(this);
        apps.addView(Ui.title(this, "要轉發的 App"));
        appsSub = Ui.subtitle(this, "載入中…");
        apps.addView(appsSub);
        appsBody = new LinearLayout(this);
        appsBody.setOrientation(LinearLayout.VERTICAL);
        apps.addView(appsBody);
        col.addView(apps, Ui.stacked(this));
        loadApps();
    }

    @Override
    protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        statusSig = "";
        super.onResume();
    }

    @Override
    public void onBandChanged() {
        if (statusBody == null) {
            return;
        }
        final String sig = NotifyPrefs.hasAccess(this) + "|" + app.notifications().forwardedCount();
        if (!sig.equals(statusSig)) {
            statusSig = sig;
            renderStatus();
        }
    }

    private void renderStatus() {
        final BandPrefs p = band.prefs();
        statusBody.removeAllViews();
        final boolean access = NotifyPrefs.hasAccess(this);
        statusBody.addView(Rows.action(this, "通知存取權", access ? "已允許" : "還沒允許：按右邊，打開 BandLink",
                access ? "已開啟" : "去設定", v -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))));
        statusBody.addView(Rows.divider(this));
        statusBody.addView(Rows.toggle(this, "轉發通知到手環", null, p.getBool(NotifyPrefs.ENABLED, true),
                on -> p.putBool(NotifyPrefs.ENABLED, on)));
        statusBody.addView(Rows.divider(this));
        statusBody.addView(Rows.toggle(this, "只在手機鎖定時轉發", null, p.getBool(NotifyPrefs.ONLY_LOCKED, false),
                on -> p.putBool(NotifyPrefs.ONLY_LOCKED, on)));
        statusBody.addView(Rows.divider(this));
        final int n = app.notifications().forwardedCount();
        statusBody.addView(Rows.action(this, "送一則測試通知", n == 0 ? "這次開 App 後還沒轉發過"
                        : String.format(Locale.ROOT, "已轉發 %d 則・最後：%s", n, app.notifications().lastForwarded()),
                "送出", v -> {
                    final boolean ok = app.notifications().send(1, getPackageName(), "BandLink", "測試通知",
                            "看到這則就代表通知轉發正常", System.currentTimeMillis(), null);
                    Toast.makeText(this, ok ? "已送到手環" : "手環沒有連線", Toast.LENGTH_SHORT).show();
                }));
    }

    private void loadApps() {
        io.execute(() -> {
            final PackageManager pm = getPackageManager();
            final Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            final List<ResolveInfo> infos = pm.queryIntentActivities(launcher, 0);
            final List<String[]> apps = new ArrayList<>();
            final Set<String> seen = new HashSet<>();
            for (final ResolveInfo ri : infos) {
                final String pkg = ri.activityInfo.packageName;
                if (pkg.equals(getPackageName()) || !seen.add(pkg)) {
                    continue;
                }
                apps.add(new String[]{pkg, ri.loadLabel(pm).toString()});
            }
            sortApps(apps);
            main.post(() -> showApps(apps));
        });
    }

    /** Apps that forward first, then the rest, each group by name. */
    private void sortApps(final List<String[]> apps) {
        final BandPrefs p = band.prefs();
        apps.sort((a, b) -> {
            final boolean oa = NotifyPrefs.isAppOn(p, a[0]);
            final boolean ob = NotifyPrefs.isAppOn(p, b[0]);
            if (oa != ob) {
                return oa ? -1 : 1;
            }
            return a[1].compareToIgnoreCase(b[1]);
        });
    }

    private void showApps(final List<String[]> apps) {
        if (isFinishing()) {
            return;
        }
        final BandPrefs p = band.prefs();
        appsSub.setVisibility(android.view.View.GONE);
        appsBody.removeAllViews();
        boolean first = true;
        for (final String[] a : apps) {
            if (!first) {
                appsBody.addView(Rows.divider(this));
            }
            first = false;
            appsBody.addView(Rows.toggle(this, a[1], null, NotifyPrefs.isAppOn(p, a[0]), on -> {
                NotifyPrefs.setApp(p, a[0], on);
                // Re-sort so a switched-on app joins the forwarded ones at the top (and a switched-off
                // one drops back), a moment later so the switch is seen flipping first.
                appsBody.postDelayed(() -> {
                    sortApps(apps);
                    showApps(apps);
                }, 250);
            }));
        }
    }
}

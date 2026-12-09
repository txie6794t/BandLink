package tw.bandlink;

import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import tw.bandlink.ui.Rows;
import tw.bandlink.ui.Ui;

/** 關於: band and app info, plus the less used pages (device setup, background, log, re-read). */
public class BandSettingsActivity extends BaseActivity {
    private LinearLayout info;
    private String signature = "";

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final LinearLayout col = buildSubpage("關於");

        final LinearLayout card = Ui.card(this);
        card.addView(Ui.title(this, "手環"));
        info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        card.addView(info);
        col.addView(card, Ui.stacked(this));

        col.addView(Ui.row(this,
                Ui.tile(this, "裝置設定", "", R.drawable.ic_settings, null,
                        v -> startActivity(new Intent(this, SettingsActivity.class))),
                Ui.tile(this, "背景常駐", "", R.drawable.ic_battery, null,
                        v -> startActivity(new Intent(this, BackgroundActivity.class)))), Ui.stacked(this));
        col.addView(Ui.row(this,
                Ui.tile(this, "除錯紀錄", "最近 10 KB", R.drawable.ic_log, null,
                        v -> startActivity(new Intent(this, LogActivity.class))),
                Ui.tile(this, "重新讀取", "", R.drawable.ic_refresh, null, v -> {
                    if (band.isConnected()) {
                        app.settings().refreshAll();
                        band.requestBattery();
                        app.watchfaces().refreshList();
                        toast("重新讀取中");
                    } else {
                        toast("手環沒有連線");
                    }
                })), Ui.stacked(this));
    }

    @Override
    public void onBandChanged() {
        if (info == null) {
            return;
        }
        final String sig = band.isConnected() + "|" + band.model() + "|" + band.firmware() + "|" + band.battery();
        if (sig.equals(signature)) {
            return;
        }
        signature = sig;
        info.removeAllViews();
        info.addView(Rows.row(this, "型號", null, value(band.model().isEmpty() ? "—" : band.model())));
        info.addView(Rows.row(this, "韌體", null, value(band.firmware().isEmpty() ? "—" : band.firmware())));
        info.addView(Rows.row(this, "電量", null, value(band.isConnected() && band.battery() >= 0 ? band.battery() + " %" : "—")));
        info.addView(Rows.row(this, "BandLink", null, value(BuildConfig.VERSION_NAME)));
    }

    private TextView value(final String s) {
        return Ui.text(this, s, 15, Ui.TEXT_DIM);
    }

    private void toast(final String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}

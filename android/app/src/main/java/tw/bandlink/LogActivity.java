package tw.bandlink;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import tw.bandlink.ui.Ui;

/** The connection log, for debugging. The auth key is never written to it. */
public class LogActivity extends BaseActivity {
    private TextView logView;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final LinearLayout col = buildSubpage("紀錄");
        final TextView copy = Ui.pillButton(this, "複製全部", true, v -> {
            final ClipboardManager cm = getSystemService(ClipboardManager.class);
            cm.setPrimaryClip(ClipData.newPlainText("BandLink log", band.logText()));
            Toast.makeText(this, "紀錄已複製（不含 auth key）", Toast.LENGTH_SHORT).show();
        });
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(this, 8), 0, Ui.dp(this, 12));
        col.addView(copy, lp);

        final LinearLayout card = Ui.card(this);
        logView = Ui.text(this, "", 11, Ui.TEXT_DIM);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setTextIsSelectable(true);
        logView.setLineSpacing(0, 1.15f);
        card.addView(logView);
        col.addView(card);
    }

    @Override
    public void onBandChanged() {
        if (logView != null) {
            logView.setText(band.logText());
        }
    }
}

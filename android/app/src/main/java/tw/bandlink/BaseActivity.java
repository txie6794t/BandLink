package tw.bandlink;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import tw.bandlink.ui.Ui;

/**
 * Black, edge-to-edge screens that pad themselves clear of the status and navigation bars, and
 * redraw whenever the band state changes while visible.
 */
public abstract class BaseActivity extends Activity implements BandManager.Observer {
    protected BandApp app;
    protected BandManager band;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        app = BandApp.of(this);
        band = app.band();
        getWindow().getDecorView().setBackgroundColor(Ui.BG);
    }

    @Override
    protected void onResume() {
        super.onResume();
        band.addObserver(this);
        onBandChanged();
    }

    @Override
    protected void onPause() {
        band.removeObserver(this);
        super.onPause();
    }

    /** Wraps content so it stays clear of the system bars. */
    protected void setContentWithInsets(final View content) {
        content.setOnApplyWindowInsetsListener((v, insets) -> {
            final android.graphics.Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsets.CONSUMED;
        });
        setContentView(content);
    }

    /** A screen with a back arrow and a big title, and a scrolling column for the content. */
    protected LinearLayout buildSubpage(final String title) {
        final LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);

        final LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        final int p = Ui.dp(this, 16);
        bar.setPadding(p, Ui.dp(this, 12), p, Ui.dp(this, 8));
        final TextView back = Ui.text(this, "←", 28, Ui.TEXT);
        back.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 20), 0);
        Ui.pressable(back, v -> finish());
        bar.addView(back);
        bar.addView(Ui.text(this, title, 30, Ui.TEXT));
        outer.addView(bar);

        final ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        final LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(p, 0, p, Ui.dp(this, 32));
        scroll.addView(column);
        outer.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentWithInsets(outer);
        return column;
    }

    @Override
    public void onBandChanged() {
        // default: nothing
    }
}

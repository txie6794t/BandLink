package tw.bandlink.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** A flat on/off switch: grey track when off, red track with a white knob on the right when on. */
public class ToggleView extends View {
    public interface OnChange {
        void onChange(boolean checked);
    }

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private boolean checked;
    private OnChange listener;

    public ToggleView(final Context c) {
        super(c);
        knob.setColor(Ui.TEXT);
        setClickable(true);
        setOnClickListener(v -> {
            if (!isEnabled()) {
                return;
            }
            checked = !checked;
            invalidate();
            if (listener != null) {
                listener.onChange(checked);
            }
        });
    }

    public void setChecked(final boolean on) {
        checked = on;
        invalidate();
    }

    public boolean isChecked() {
        return checked;
    }

    public void setOnChange(final OnChange l) {
        listener = l;
    }

    @Override
    public void setEnabled(final boolean enabled) {
        super.setEnabled(enabled);
        setAlpha(enabled ? 1f : 0.35f);
    }

    @Override
    protected void onMeasure(final int w, final int h) {
        setMeasuredDimension(Ui.dp(getContext(), 50), Ui.dp(getContext(), 30));
    }

    @Override
    protected void onDraw(final Canvas c) {
        box.set(0, 0, getWidth(), getHeight());
        final float r = getHeight() / 2f;
        track.setColor(checked ? Ui.ACCENT : Ui.TRACK);
        c.drawRoundRect(box, r, r, track);
        final float kr = r - Ui.dp(getContext(), 4);
        final float cx = checked ? getWidth() - r : r;
        c.drawCircle(cx, r, kr, knob);
    }
}

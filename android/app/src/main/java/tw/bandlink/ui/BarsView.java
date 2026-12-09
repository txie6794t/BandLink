package tw.bandlink.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Simple vertical bars with a label under each; the last bar is drawn in the accent colour. */
public class BarsView extends View {
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private float[] values = new float[0];
    private String[] labels = new String[0];

    public BarsView(final Context c) {
        super(c);
        label.setColor(Ui.TEXT_DIM);
        label.setTextSize(Ui.dp(c, 11));
        label.setTextAlign(Paint.Align.CENTER);
    }

    public void setData(final float[] v, final String[] l) {
        values = v;
        labels = l;
        invalidate();
    }

    @Override
    protected void onMeasure(final int w, final int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Ui.dp(getContext(), 120));
    }

    @Override
    protected void onDraw(final Canvas c) {
        if (values.length == 0) {
            return;
        }
        float max = 0;
        for (final float v : values) {
            max = Math.max(max, v);
        }
        final float labelH = Ui.dp(getContext(), 18);
        final float top = Ui.dp(getContext(), 4);
        final float h = getHeight() - labelH - top;
        final float slot = getWidth() / (float) values.length;
        final float w = Math.min(slot * 0.55f, Ui.dp(getContext(), 22));
        final float rad = w / 2f;
        for (int i = 0; i < values.length; i++) {
            final float cx = slot * i + slot / 2f;
            final float bh = max <= 0 ? 0 : Math.max(values[i] > 0 ? w : 0, h * values[i] / max);
            bar.setColor(Ui.TRACK);
            r.set(cx - w / 2f, top, cx + w / 2f, top + h);
            c.drawRoundRect(r, rad, rad, bar);
            if (bh > 0) {
                bar.setColor(i == values.length - 1 ? Ui.ACCENT : Ui.TEXT);
                r.set(cx - w / 2f, top + h - bh, cx + w / 2f, top + h);
                c.drawRoundRect(r, rad, rad, bar);
            }
            if (i < labels.length) {
                c.drawText(labels[i], cx, getHeight() - Ui.dp(getContext(), 3), label);
            }
        }
    }
}

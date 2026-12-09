package tw.bandlink.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.view.View;

/**
 * Three nested stadium-shaped tracks (calories, steps, standing), each filled clockwise from the
 * top centre in proportion to its goal.
 */
public class ActivityTrackView extends View {
    private static final int[] COLORS = {Ui.ACCENT, Ui.TEXT, 0xFF8A8A8A};

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] fractions = new float[3];
    private final Path path = new Path();
    private final Path segment = new Path();
    private final RectF r = new RectF();

    public ActivityTrackView(final Context context) {
        super(context);
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setColor(Ui.TRACK);
        trackPaint.setStrokeCap(Paint.Cap.ROUND);
        fillPaint.setStyle(Paint.Style.STROKE);
        fillPaint.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setFractions(final float calories, final float steps, final float standing) {
        fractions[0] = clamp(calories);
        fractions[1] = clamp(steps);
        fractions[2] = clamp(standing);
        invalidate();
    }

    private static float clamp(final float f) {
        return Float.isNaN(f) ? 0f : Math.max(0f, Math.min(1f, f));
    }

    @Override
    protected void onDraw(final Canvas c) {
        final float stroke = getHeight() * 0.075f;
        final float gap = stroke * 1.35f;
        trackPaint.setStrokeWidth(stroke);
        fillPaint.setStrokeWidth(stroke);
        for (int i = 0; i < 3; i++) {
            final float inset = stroke / 2f + i * gap;
            r.set(inset, inset, getWidth() - inset, getHeight() - inset);
            stadium(r);
            c.drawPath(path, trackPaint);
            if (fractions[i] > 0.001f) {
                final PathMeasure pm = new PathMeasure(path, false);
                segment.reset();
                pm.getSegment(0, pm.getLength() * fractions[i], segment, true);
                fillPaint.setColor(COLORS[i]);
                c.drawPath(segment, fillPaint);
            }
        }
    }

    /** Stadium path starting at the top centre, clockwise. */
    private void stadium(final RectF b) {
        final float rad = b.height() / 2f;
        final float cx = b.centerX();
        path.reset();
        path.moveTo(cx, b.top);
        path.lineTo(b.right - rad, b.top);
        path.arcTo(b.right - 2 * rad, b.top, b.right, b.bottom, -90, 180, false);
        path.lineTo(b.left + rad, b.bottom);
        path.arcTo(b.left, b.top, b.left + 2 * rad, b.bottom, 90, 180, false);
        path.lineTo(cx, b.top);
    }
}

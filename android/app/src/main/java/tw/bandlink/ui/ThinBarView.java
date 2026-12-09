package tw.bandlink.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** The short thin level line under the device name (battery), or a progress bar. */
public class ThinBarView extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private float fraction = 0f;

    public ThinBarView(final Context context) {
        super(context);
        track.setColor(Ui.TRACK);
        fill.setColor(Ui.TEXT);
    }

    public void setFraction(final float f) {
        fraction = Math.max(0f, Math.min(1f, f));
        invalidate();
    }

    public void setFillColor(final int color) {
        fill.setColor(color);
        invalidate();
    }

    @Override
    protected void onDraw(final Canvas c) {
        final float h = getHeight();
        r.set(0, 0, getWidth(), h);
        c.drawRoundRect(r, h / 2f, h / 2f, track);
        if (fraction > 0f) {
            r.right = getWidth() * fraction;
            c.drawRoundRect(r, h / 2f, h / 2f, fill);
        }
    }
}

package tw.bandlink.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

/** A watchface preview clipped to the band's capsule screen, with an optional outline. */
public class FaceThumbView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final RectF box = new RectF();
    private Bitmap bitmap;
    private boolean active;
    private String fallback = "";

    public FaceThumbView(final Context context) {
        super(context);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Ui.dp(context, 2));
        paint.setTextAlign(Paint.Align.CENTER);
    }

    public void setFace(final Bitmap b, final boolean isActive, final String nameWhenNoPreview) {
        bitmap = b;
        active = isActive;
        fallback = nameWhenNoPreview == null ? "" : nameWhenNoPreview;
        invalidate();
    }

    @Override
    protected void onMeasure(final int widthSpec, final int heightSpec) {
        final int w = MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(w, Math.round(w * 520f / 212f));
    }

    @Override
    protected void onDraw(final Canvas c) {
        final float inset = stroke.getStrokeWidth();
        box.set(inset, inset, getWidth() - inset, getHeight() - inset);
        final float r = box.width() * Ui.CAP_RATIO;
        Ui.capsule(clip, box);
        c.save();
        c.clipPath(clip);
        c.drawColor(0xFF0A0A0A);
        if (bitmap != null) {
            c.drawBitmap(bitmap, new Rect(0, 0, bitmap.getWidth(), bitmap.getHeight()), box, paint);
        } else if (!fallback.isEmpty()) {
            paint.setColor(Ui.TEXT_DIM);
            paint.setTextSize(Ui.dp(getContext(), 11));
            c.drawText(fallback, box.centerX(), box.centerY(), paint);
        }
        c.restore();
        stroke.setColor(active ? Ui.TEXT : Ui.TRACK);
        // Active = white outline. (A red dot used to mark it, but it sat on top of faces' own bottom marks.)
        c.drawPath(clip, stroke);
    }
}

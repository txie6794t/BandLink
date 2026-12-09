package tw.bandlink.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Shows a short string (numbers, times) in {@link DotFont}. */
public class DotMatrixView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private CharSequence text = "";
    private float pitch;
    private boolean alignRight = false;

    public DotMatrixView(final Context context, final float pitchDp) {
        super(context);
        pitch = pitchDp * context.getResources().getDisplayMetrics().density;
        paint.setColor(Ui.TEXT);
        paint.setStyle(Paint.Style.FILL);
    }

    public void setText(final CharSequence t) {
        final CharSequence newText = t == null ? "" : t;
        if (!newText.toString().contentEquals(text)) {
            text = newText;
            requestLayout();
            invalidate();
        }
    }

    public void setColor(final int color) {
        paint.setColor(color);
        invalidate();
    }

    public void setAlignRight(final boolean right) {
        alignRight = right;
        invalidate();
    }

    @Override
    protected void onMeasure(final int widthMeasureSpec, final int heightMeasureSpec) {
        final int w = (int) Math.ceil(DotFont.width(text, pitch)) + getPaddingLeft() + getPaddingRight();
        final int h = (int) Math.ceil(DotFont.ROWS * pitch) + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(resolveSize(w, widthMeasureSpec), resolveSize(h, heightMeasureSpec));
    }

    @Override
    protected void onDraw(final Canvas canvas) {
        final float w = DotFont.width(text, pitch);
        final float x = alignRight ? getWidth() - getPaddingRight() - w : getPaddingLeft();
        DotFont.draw(canvas, text, x, getPaddingTop(), pitch, paint);
    }
}

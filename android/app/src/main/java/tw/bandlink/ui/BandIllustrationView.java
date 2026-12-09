package tw.bandlink.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.util.Calendar;
import java.util.Locale;

/**
 * A drawn (not photographed) band: pill-shaped body with straps, and a tall screen showing the
 * live time in the dot font, the date and the battery level.
 */
public class BandIllustrationView extends View {
    // Bezel drawn thinner than the real ~3.5 mm (user preference); the body is sized around the
    // 212x520 screen so the screen keeps its true shape.
    private static final float BEZEL = 0.06f;  // of the body width, on every side
    private static final float SCREEN_H_OVER_W = 520f / 212f;
    private static final float BODY_H_OVER_W = (1 - 2 * BEZEL) * SCREEN_H_OVER_W + 2 * BEZEL;

    private final Paint strap = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint screen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dots = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accent = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    private final Paint facePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path clip = new Path();
    private Bitmap face;  // preview of the face the band is showing (BandLink faces only)
    private int battery = -1;
    private boolean connected = false;
    private final Runnable tick = this::invalidate;

    public BandIllustrationView(final Context context) {
        super(context);
        dots.setColor(Ui.TEXT);
        dim.setColor(Ui.TEXT_DIM);
        accent.setColor(Ui.ACCENT);
        track.setColor(Ui.TRACK);
        screen.setColor(0xFF050505);
    }

    public void setBattery(final int level, final boolean isConnected) {
        if (level != battery || isConnected != connected) {
            battery = level;
            connected = isConnected;
            invalidate();
        }
    }

    /** Show this face preview on the drawn screen; null falls back to the drawn clock. */
    public void setFace(final Bitmap preview) {
        setFace(preview, null);
    }

    /**
     * Preview of the band's face, or null plus the face's name for faces without a preview (from
     * Xiaomi): the drawn clock then shows the name under it.
     */
    public void setFace(final Bitmap preview, final String name) {
        final String n = name == null ? "" : name;
        if (preview != face || !n.equals(faceName)) {
            face = preview;
            faceName = n;
            invalidate();
        }
    }

    private String faceName = "";
    private final android.graphics.Paint namePaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(final Canvas c) {
        final float w = getWidth();
        final float h = getHeight();
        final float cx = w / 2f;

        final float bodyH = Math.min(h * 0.74f, w * 0.9f * BODY_H_OVER_W);
        final float bodyW = bodyH / BODY_H_OVER_W;
        final float bodyTop = (h - bodyH) / 2f;
        final float strapW = bodyW * 0.80f;

        // Straps: fade out toward the edges so the band floats on the black page.
        strap.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0x00222224, 0xFF2C2C2F, 0xFF2C2C2F, 0x00222224},
                new float[]{0f, 0.22f, 0.78f, 1f}, Shader.TileMode.CLAMP));
        r.set(cx - strapW / 2f, 0, cx + strapW / 2f, h);
        c.drawRoundRect(r, strapW * 0.2f, strapW * 0.2f, strap);

        // Body: brushed graphite.
        body.setShader(new LinearGradient(cx - bodyW / 2f, 0, cx + bodyW / 2f, 0,
                new int[]{0xFF2A2A2C, 0xFF4A4A4E, 0xFF2A2A2C}, null, Shader.TileMode.CLAMP));
        r.set(cx - bodyW / 2f, bodyTop, cx + bodyW / 2f, bodyTop + bodyH);
        Ui.capsule(clip, r);
        c.drawPath(clip, body);

        // Screen.
        final float insetX = bodyW * BEZEL;
        final float insetY = bodyW * BEZEL;
        r.set(cx - bodyW / 2f + insetX, bodyTop + insetY, cx + bodyW / 2f - insetX, bodyTop + bodyH - insetY);
        Ui.capsule(clip, r);
        c.drawPath(clip, screen);
        final float sw = r.width();
        final float sTop = r.top;
        final float sH = r.height();

        if (face != null) {
            // The face preview keeps the band's 212x520 aspect; fit it inside the screen.
            final float scale = Math.min(sw / face.getWidth(), sH / face.getHeight());
            final float fw = face.getWidth() * scale;
            final float fh = face.getHeight() * scale;
            final RectF dst = new RectF(cx - fw / 2f, sTop + (sH - fh) / 2f, cx + fw / 2f, sTop + (sH + fh) / 2f);
            Ui.capsule(clip, dst);
            c.save();
            c.clipPath(clip);
            c.drawBitmap(face, null, dst, facePaint);
            c.restore();
            return;
        }

        // Time, stacked hours over minutes.
        final Calendar now = Calendar.getInstance();
        final String hh = String.format(Locale.ROOT, "%02d", now.get(Calendar.HOUR_OF_DAY));
        final String mm = String.format(Locale.ROOT, "%02d", now.get(Calendar.MINUTE));
        final float pitch = sw * 0.62f / DotFont.columns("00");
        final float timeH = DotFont.ROWS * pitch;
        float y = sTop + sH * 0.22f;
        DotFont.draw(c, hh, cx - DotFont.width(hh, pitch) / 2f, y, pitch, dots);
        y += timeH + pitch * 1.6f;
        dots.setColor(Ui.ACCENT);
        DotFont.draw(c, mm, cx - DotFont.width(mm, pitch) / 2f, y, pitch, dots);
        dots.setColor(Ui.TEXT);
        y += timeH + pitch * 2.2f;

        // Date.
        final String date = String.format(Locale.ROOT, "%d/%02d", now.get(Calendar.MONTH) + 1, now.get(Calendar.DATE));
        final float small = pitch * 0.42f;
        DotFont.draw(c, date, cx - DotFont.width(date, small) / 2f, y, small, dim);

        // Name of a face we have no picture of (one from Xiaomi).
        if (!faceName.isEmpty()) {
            namePaint.setColor(Ui.TEXT_DIM);
            namePaint.setTextAlign(android.graphics.Paint.Align.CENTER);
            namePaint.setTextSize(sw * 0.11f);
            String n = faceName;
            while (n.length() > 1 && namePaint.measureText(n) > sw * 0.8f) {
                n = n.substring(0, n.length() - 1);
            }
            c.drawText(n.equals(faceName) ? n : n + "…", cx, sTop + sH * 0.78f, namePaint);
        }

        // Battery bar near the bottom of the screen.
        final float barW = sw * 0.42f;
        final float barH = Math.max(3f, pitch * 0.35f);
        final float barY = sTop + sH * 0.86f;
        r.set(cx - barW / 2f, barY, cx + barW / 2f, barY + barH);
        c.drawRoundRect(r, barH / 2f, barH / 2f, track);
        if (connected && battery >= 0) {
            r.right = r.left + barW * Math.min(100, battery) / 100f;
            c.drawRoundRect(r, barH / 2f, barH / 2f, battery <= 20 ? accent : dots);
        }

        // Redraw at the start of the next minute.
        removeCallbacks(tick);
        final long msToNextMinute = 60_000 - (System.currentTimeMillis() % 60_000) + 50;
        postDelayed(tick, msToNextMinute);
    }
}

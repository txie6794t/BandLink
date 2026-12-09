package tw.bandlink.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Shared look: black background, dark rounded cards, white text, red only as an accent.
 * Press feedback is a quick scale-down, so every tap feels answered.
 */
public final class Ui {
    public static final int BG = 0xFF000000;
    public static final int CARD = 0xFF1C1C1C;
    public static final int CARD_RAISED = 0xFF2A2A2A;
    public static final int TEXT = 0xFFFFFFFF;
    public static final int TEXT_DIM = 0xFF8E8E8E;
    public static final int TEXT_FAINT = 0xFF5A5A5A;
    public static final int TRACK = 0xFF333333;
    public static final int ACCENT = 0xFFD71921;
    public static final int GOOD = 0xFF34C759;

    private Ui() {
    }

    public static int dp(final Context c, final float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable rounded(final int color, final float radiusPx) {
        final GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusPx);
        return d;
    }

    public static GradientDrawable circle(final int color) {
        final GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    public static TextView text(final Context c, final CharSequence s, final float sp, final int color) {
        final TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        return t;
    }

    public static TextView title(final Context c, final CharSequence s) {
        return text(c, s, 19, TEXT);
    }

    public static TextView subtitle(final Context c, final CharSequence s) {
        final TextView t = text(c, s, 15, TEXT_DIM);
        t.setPadding(0, dp(c, 6), 0, 0);
        return t;
    }

    public static Typeface serif() {
        return Typeface.create("serif", Typeface.NORMAL);
    }

    public static ImageView icon(final Context c, final int drawableRes, final int sizeDp) {
        final ImageView iv = new ImageView(c);
        iv.setImageResource(drawableRes);
        iv.setImageTintList(ColorStateList.valueOf(TEXT));
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return iv;
    }

    /** A card container: dark rounded background, generous padding. */
    public static LinearLayout card(final Context c) {
        final LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rounded(CARD, dp(c, 28)));
        final int p = dp(c, 20);
        card.setPadding(p, p, p, p);
        return card;
    }

    /**
     * A grid tile like the reference design: title, grey subtitle, line icon bottom-left.
     * Returns the card; {@code subtitleOut[0]} receives the subtitle view for later updates.
     */
    public static LinearLayout tile(final Context c, final String title, final String subtitle,
                                    final int iconRes, final TextView[] subtitleOut,
                                    final View.OnClickListener onClick) {
        final LinearLayout card = card(c);
        card.setMinimumHeight(dp(c, 156));
        card.addView(title(c, title));
        final TextView sub = subtitle(c, subtitle);
        card.addView(sub);
        if (subtitleOut != null) {
            subtitleOut[0] = sub;
        } else if (subtitle == null || subtitle.isEmpty()) {
            sub.setVisibility(View.GONE);
        }
        final View spacer = new View(c);
        card.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));
        card.addView(icon(c, iconRes, 30));
        pressable(card, onClick);
        return card;
    }

    /** Two tiles side by side. */
    public static LinearLayout row(final Context c, final View left, final View right) {
        // Measured at its natural height: inside a fill-viewport ScrollView the tiles' weighted spacer
        // would otherwise stretch them to the whole screen.
        final LinearLayout row = new LinearLayout(c) {
            @Override
            protected void onMeasure(final int widthSpec, final int heightSpec) {
                super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            }
        };
        row.setOrientation(LinearLayout.HORIZONTAL);
        final int gap = dp(c, 6);
        final LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        lp1.setMargins(0, 0, gap, 0);
        row.addView(left, lp1);
        final LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        lp2.setMargins(gap, 0, 0, 0);
        if (right != null) {
            row.addView(right, lp2);
        } else {
            row.addView(new View(c), lp2);
        }
        return row;
    }

    /** Vertical spacing between cards. */
    public static LinearLayout.LayoutParams stacked(final Context c) {
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(c, 12), 0, 0);
        return lp;
    }

    /** Press feedback: scale to 0.97 on touch-down, spring back on release. */
    @SuppressLint("ClickableViewAccessibility")
    public static void pressable(final View v, final View.OnClickListener onClick) {
        if (onClick == null) {
            return;
        }
        v.setClickable(true);
        v.setOnClickListener(onClick);
        final DecelerateInterpolator ease = new DecelerateInterpolator();
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(110).setInterpolator(ease).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f).setDuration(160).setInterpolator(ease).start();
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    /** A round button (the top-right "..." style). */
    public static TextView roundButton(final Context c, final String label, final int sizeDp,
                                       final View.OnClickListener onClick) {
        final TextView b = text(c, label, 22, TEXT);
        b.setGravity(Gravity.CENTER);
        b.setBackground(circle(CARD));
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        pressable(b, onClick);
        return b;
    }

    /** A pill-shaped primary button (white on black, like the reference's selected state). */
    public static TextView pillButton(final Context c, final String label, final boolean primary,
                                      final View.OnClickListener onClick) {
        final TextView b = text(c, label, 16, primary ? BG : TEXT);
        b.setGravity(Gravity.CENTER);
        b.setBackground(rounded(primary ? TEXT : CARD_RAISED, dp(c, 24)));
        final int ph = dp(c, 20);
        final int pv = dp(c, 13);
        b.setPadding(ph, pv, ph, pv);
        pressable(b, onClick);
        return b;
    }

    /** Cap height / width of the band's capsule screen (half-ellipse ends, measured from a photo of the band). */
    public static final float CAP_RATIO = 118f / 212f;

    /** Sets path to the band's capsule screen shape filling box. */
    public static void capsule(final Path path, final RectF box) {
        final float cap = box.width() * CAP_RATIO;
        path.reset();
        path.arcTo(new RectF(box.left, box.top, box.right, box.top + 2 * cap), 180, 180, true);
        path.lineTo(box.right, box.bottom - cap);
        path.arcTo(new RectF(box.left, box.bottom - 2 * cap, box.right, box.bottom), 0, 180, false);
        path.close();
    }
}

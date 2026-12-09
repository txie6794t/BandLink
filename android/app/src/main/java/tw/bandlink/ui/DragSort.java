package tw.bandlink.ui;

import android.annotation.SuppressLint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import tw.bandlink.R;

/**
 * Drag-to-reorder for a vertical LinearLayout whose children are the items (no dividers in
 * between). Pressing an item's handle lifts it; the other items slide out of the way; on release
 * {@link OnMoved#moved} gets the old and new index and the caller re-renders. Scrolls the
 * enclosing ScrollView when the finger nears its top or bottom edge.
 */
public final class DragSort {
    public interface OnMoved {
        void moved(int from, int to);
    }

    /** View tag key for the translation a row is animating to. */
    private static final int TARGET = R.id.drag_target;

    private DragSort() {
    }

    @SuppressLint("ClickableViewAccessibility")
    public static void attach(final LinearLayout list, final View item, final View handle, final OnMoved cb) {
        handle.setOnTouchListener(new View.OnTouchListener() {
            private int from;
            private int to;
            private float startRawY;
            private int startScroll;
            private float lastRawY;
            private ScrollView scroll;
            private final Runnable autoScroll = new Runnable() {
                @Override
                public void run() {
                    if (scroll == null) {
                        return;
                    }
                    final int step = edgeStep(lastRawY);
                    if (step != 0) {
                        scroll.scrollBy(0, step);
                        follow();
                        scroll.postOnAnimation(this);
                    }
                }
            };

            @Override
            public boolean onTouch(final View v, final MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        from = list.indexOfChild(item);
                        to = from;
                        startRawY = e.getRawY();
                        lastRawY = startRawY;
                        scroll = findScroll(list);
                        startScroll = scroll != null ? scroll.getScrollY() : 0;
                        final ViewParent p = list.getParent();
                        if (p != null) {
                            p.requestDisallowInterceptTouchEvent(true);
                        }
                        // The raised card reaches a little past the row on both sides so the row's own
                        // content never sits on its edge; the parents must not clip it.
                        final int out = Ui.dp(item.getContext(), 12);
                        for (ViewParent q = list; q instanceof android.view.ViewGroup && !(q instanceof ScrollView);
                             q = q.getParent()) {
                            ((android.view.ViewGroup) q).setClipChildren(false);
                            ((android.view.ViewGroup) q).setClipToPadding(false);
                        }
                        item.setElevation(Ui.dp(item.getContext(), 8));
                        // Not an InsetDrawable: a background's padding becomes the view's padding, and the
                        // negative insets shifted the row's content (and stayed after the drop).
                        item.setBackground(new LiftedCard(Ui.dp(item.getContext(), 14), out));
                        item.performHapticFeedback(HapticFeedbackConstants.GESTURE_START);
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        final boolean wasScrolling = edgeStep(lastRawY) != 0;
                        lastRawY = e.getRawY();
                        follow();
                        if (!wasScrolling && edgeStep(lastRawY) != 0 && scroll != null) {
                            scroll.postOnAnimation(autoScroll);
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (scroll != null) {
                            scroll.removeCallbacks(autoScroll);
                        }
                        for (int i = 0; i < list.getChildCount(); i++) {
                            final View c = list.getChildAt(i);
                            c.animate().cancel();
                            c.setTranslationY(0);
                            c.setTag(TARGET, null);
                        }
                        item.setElevation(0);
                        item.setBackground(null);
                        item.setTranslationY(0);
                        item.performHapticFeedback(HapticFeedbackConstants.GESTURE_END);
                        if (to != from) {
                            // Re-render after this touch event is fully dispatched: rebuilding the
                            // list while the touched row is still dispatching crashed in dispatchDraw.
                            final int f = from;
                            final int t = to;
                            list.post(() -> cb.moved(f, t));
                        }
                        return true;
                    default:
                        return false;
                }
            }

            /** Pixels to scroll this frame when the finger is near the ScrollView's edges. */
            private int edgeStep(final float rawY) {
                if (scroll == null) {
                    return 0;
                }
                final int[] loc = new int[2];
                scroll.getLocationOnScreen(loc);
                final float zone = Ui.dp(scroll.getContext(), 72);
                final float top = loc[1] + zone;
                final float bottom = loc[1] + scroll.getHeight() - zone;
                final int max = Ui.dp(scroll.getContext(), 14);
                if (rawY < top && scroll.canScrollVertically(-1)) {
                    return -Math.max(2, Math.round(max * Math.min(1f, (top - rawY) / zone)));
                }
                if (rawY > bottom && scroll.canScrollVertically(1)) {
                    return Math.max(2, Math.round(max * Math.min(1f, (rawY - bottom) / zone)));
                }
                return 0;
            }

            /** Move the lifted item under the finger and shift the others. */
            private void follow() {
                final int scrolled = scroll != null ? scroll.getScrollY() - startScroll : 0;
                final float dy = lastRawY - startRawY + scrolled;
                final float minDy = -item.getTop();
                final float maxDy = list.getHeight() - item.getBottom();
                final float clamped = Math.max(minDy, Math.min(maxDy, dy));
                item.setTranslationY(clamped);
                // The others make way as soon as the lifted item covers half of one: its leading edge
                // (top when moving up, bottom when moving down) against each neighbour's centre.
                final float edge = clamped < 0 ? item.getTop() + clamped : item.getBottom() + clamped;
                int target = 0;
                for (int i = 0; i < list.getChildCount(); i++) {
                    final View c = list.getChildAt(i);
                    if (c != item && c.getTop() + c.getHeight() / 2f < edge) {
                        target++;
                    }
                }
                if (target != to) {
                    item.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK);
                }
                to = target;
                final int h = item.getHeight();
                for (int i = 0; i < list.getChildCount(); i++) {
                    final View c = list.getChildAt(i);
                    if (c == item) {
                        continue;
                    }
                    float shift = 0;
                    if (from < to && i > from && i <= to) {
                        shift = -h;
                    } else if (to < from && i >= to && i < from) {
                        shift = h;
                    }
                    // Only start an animation when the target changes: touch screens report moves far
                    // more often than frames, and restarting every event kept the rows from moving.
                    final Object was = c.getTag(TARGET);
                    if (was == null ? shift != 0 : (Float) was != shift) {
                        c.setTag(TARGET, shift);
                        c.animate().translationY(shift).setDuration(120).start();
                    }
                }
            }
        });
    }

    /** Raised rounded card drawn {@code out} px wider than the row on each side; reports no padding. */
    private static final class LiftedCard extends android.graphics.drawable.Drawable {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF r = new android.graphics.RectF();
        private final float radius;
        private final int out;

        LiftedCard(final float radius, final int out) {
            this.radius = radius;
            this.out = out;
            paint.setColor(Ui.CARD_RAISED);
        }

        @Override
        public void draw(final android.graphics.Canvas c) {
            r.set(getBounds());
            r.inset(-out, 0);
            c.drawRoundRect(r, radius, radius, paint);
        }

        @Override
        public void getOutline(final android.graphics.Outline outline) {
            final android.graphics.Rect b = getBounds();
            outline.setRoundRect(b.left - out, b.top, b.right + out, b.bottom, radius);
        }

        @Override
        public void setAlpha(final int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(final android.graphics.ColorFilter cf) {
            paint.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    private static ScrollView findScroll(final View v) {
        ViewParent p = v.getParent();
        while (p != null) {
            if (p instanceof ScrollView) {
                return (ScrollView) p;
            }
            p = p.getParent();
        }
        return null;
    }
}

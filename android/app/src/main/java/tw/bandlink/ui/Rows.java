package tw.bandlink.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Setting rows for the band settings screens: label (+ grey hint) on the left, a control on the right. */
public final class Rows {
    public interface IntPick {
        void pick(int index);
    }

    private Rows() {
    }

    public static LinearLayout row(final Context c, final String label, final String hint, final View right) {
        final LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 12));
        final LinearLayout left = new LinearLayout(c);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(Ui.text(c, label, 16, Ui.TEXT));
        if (hint != null && !hint.isEmpty()) {
            final TextView h = Ui.text(c, hint, 12, Ui.TEXT_DIM);
            h.setPadding(0, Ui.dp(c, 2), 0, 0);
            left.addView(h);
        }
        row.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (right != null) {
            final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(Ui.dp(c, 12), 0, 0, 0);
            row.addView(right, lp);
        }
        return row;
    }

    public static LinearLayout toggle(final Context c, final String label, final String hint, final boolean on,
                                      final ToggleView.OnChange change) {
        final ToggleView t = new ToggleView(c);
        t.setChecked(on);
        t.setOnChange(change);
        return row(c, label, hint, t);
    }

    /** A row showing the current choice; tapping opens a single-choice list. */
    public static LinearLayout choice(final Context c, final String label, final String hint, final String[] options,
                                      final int selected, final IntPick pick) {
        final TextView value = Ui.text(c, selected >= 0 && selected < options.length ? options[selected] + "  ›" : "—  ›",
                15, Ui.TEXT_DIM);
        final LinearLayout row = row(c, label, hint, value);
        Ui.pressable(row, v -> dialog(c).setTitle(label)
                .setSingleChoiceItems(options, selected, (d, which) -> {
                    d.dismiss();
                    if (which != selected) {
                        pick.pick(which);
                    }
                })
                .setNegativeButton("取消", null)
                .show());
        return row;
    }

    /** A row with a value on the right that runs {@code click} when tapped. */
    public static LinearLayout action(final Context c, final String label, final String hint, final String value,
                                      final View.OnClickListener click) {
        final LinearLayout row = row(c, label, hint, Ui.text(c, value + "  ›", 15, Ui.TEXT_DIM));
        Ui.pressable(row, click);
        return row;
    }

    public static View divider(final Context c) {
        final View v = new View(c);
        v.setBackgroundColor(Ui.TRACK);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        return v;
    }

    /** Small square text button (arrows, delete) used in reorderable lists. */
    public static TextView mini(final Context c, final String label, final View.OnClickListener click) {
        final TextView b = Ui.text(c, label, 16, click == null ? Ui.TEXT_FAINT : Ui.TEXT);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.rounded(Ui.CARD_RAISED, Ui.dp(c, 12)));
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(c, 36), Ui.dp(c, 36));
        lp.setMargins(Ui.dp(c, 6), 0, 0, 0);
        b.setLayoutParams(lp);
        Ui.pressable(b, click);
        return b;
    }

    public static AlertDialog.Builder dialog(final Context c) {
        return new AlertDialog.Builder(c, android.R.style.Theme_DeviceDefault_Dialog_Alert);
    }
}

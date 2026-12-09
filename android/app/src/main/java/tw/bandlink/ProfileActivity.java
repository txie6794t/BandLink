package tw.bandlink;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

import tw.bandlink.ui.Rows;
import tw.bandlink.ui.Ui;

/**
 * Profile and daily goals. Stored in the app (the band cannot report them back) and sent to the
 * band with "送到手環"; the health page's rings use the same goals.
 */
public class ProfileActivity extends BaseActivity {
    private LinearLayout body;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final LinearLayout col = buildSubpage("個人資料與目標");
        final LinearLayout card = Ui.card(this);
        card.addView(Ui.title(this, "資料"));
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        card.addView(body);
        col.addView(card, Ui.stacked(this));

        final TextView send = Ui.pillButton(this, "送到手環", true, v -> {
            if (!band.isConnected()) {
                toast("手環沒有連線，已存在手機裡");
                return;
            }
            app.settings().pushUserInfo();
            toast("已送出個人資料與目標");
        });
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(this, 16), 0, 0);
        col.addView(send, lp);
        render();
    }

    private void render() {
        final BandPrefs p = band.prefs();
        body.removeAllViews();
        body.addView(number("身高", BandPrefs.HEIGHT, "公分", 100, 250));
        body.addView(Rows.divider(this));
        body.addView(number("體重", BandPrefs.WEIGHT, "公斤", 20, 300));
        body.addView(Rows.divider(this));
        body.addView(Rows.action(this, "生日", null, String.format(Locale.ROOT, "%04d-%02d-%02d",
                p.getInt(BandPrefs.BIRTH_YEAR), p.getInt(BandPrefs.BIRTH_MONTH), p.getInt(BandPrefs.BIRTH_DAY)), v ->
                new DatePickerDialog(this, android.R.style.Theme_DeviceDefault_Dialog_Alert, (dp, y, m, d) -> {
                    p.putInt(BandPrefs.BIRTH_YEAR, y);
                    p.putInt(BandPrefs.BIRTH_MONTH, m + 1);
                    p.putInt(BandPrefs.BIRTH_DAY, d);
                    render();
                }, p.getInt(BandPrefs.BIRTH_YEAR), p.getInt(BandPrefs.BIRTH_MONTH) - 1, p.getInt(BandPrefs.BIRTH_DAY)).show()));
        body.addView(Rows.divider(this));
        body.addView(Rows.choice(this, "性別", null, new String[]{"男", "女"}, p.getInt(BandPrefs.GENDER) == 2 ? 1 : 0, i -> {
            p.putInt(BandPrefs.GENDER, i == 1 ? 2 : 1);
            render();
        }));
        body.addView(Rows.divider(this));
        body.addView(number("每日步數目標", BandPrefs.GOAL_STEPS, "步", 1000, 50000));
        body.addView(Rows.divider(this));
        body.addView(number("每日卡路里目標", BandPrefs.GOAL_CALORIES, "千卡", 50, 3000));
        body.addView(Rows.divider(this));
        body.addView(number("站立目標", BandPrefs.GOAL_STANDING, "小時", 1, 16));
        body.addView(Rows.divider(this));
        body.addView(number("活動時間目標", BandPrefs.GOAL_MOVING, "分鐘", 5, 300));
        body.addView(Rows.divider(this));
        final int age = tw.bandlink.features.HeartZones.age(p);
        body.addView(Rows.row(this, "有氧／無氧閾值", null, Ui.text(this,
                "約 " + tw.bandlink.features.HeartZones.aerobic(age) + "／"
                        + tw.bandlink.features.HeartZones.anaerobic(age) + " bpm", 15, Ui.TEXT_DIM)));
    }

    private LinearLayout number(final String label, final String key, final String unit, final int min, final int max) {
        final BandPrefs p = band.prefs();
        return Rows.action(this, label, null, p.getInt(key) + " " + unit, v -> {
            final EditText f = new EditText(this);
            f.setInputType(InputType.TYPE_CLASS_NUMBER);
            f.setText(String.valueOf(p.getInt(key)));
            f.setSelectAllOnFocus(true);
            final int pad = Ui.dp(this, 20);
            final LinearLayout wrap = new LinearLayout(this);
            wrap.setPadding(pad, pad / 2, pad, 0);
            wrap.addView(f, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
            Rows.dialog(this).setTitle(label + "（" + unit + "）")
                    .setView(wrap)
                    .setPositiveButton("確定", (d, w) -> {
                        try {
                            final int n = Integer.parseInt(f.getText().toString().trim());
                            if (n < min || n > max) {
                                toast("要在 " + min + "–" + max + " 之間");
                                return;
                            }
                            p.putInt(key, n);
                            render();
                        } catch (final NumberFormatException e) {
                            toast("請輸入數字");
                        }
                    })
                    .setNegativeButton("取消", null)
                    .show();
        });
    }

    private void toast(final String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}

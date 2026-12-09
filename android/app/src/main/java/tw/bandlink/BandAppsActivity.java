package tw.bandlink;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import tw.bandlink.features.WearAppFeature;
import tw.bandlink.ui.Rows;
import tw.bandlink.ui.Ui;
import tw.bandlink.xiaomi.RpkFile;

/**
 * App 管理: the band's built-in app menu and widget pages (from BandMenuActivity), third-party apps
 * (bundled with BandLink and on the band).
 */
public class BandAppsActivity extends BandMenuActivity {
    private static final int REQ_OPEN = 41;

    private static final class Bundled {
        String pkg;
        String name;
        String description;
        String file;
        String icon;
        boolean phone;
        int versionCode;
    }

    private final List<Bundled> bundled = new ArrayList<>();
    private LinearLayout installCard;
    private LinearLayout bundledList;
    private LinearLayout onBand;
    private String rendered = "";

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        loadBundled();
        final LinearLayout col = buildSubpage("App 管理");

        installCard = Ui.card(this);
        col.addView(installCard, Ui.stacked(this));
        installCard.setVisibility(View.GONE);

        addMenuCard(col);

        final LinearLayout bundledCard = Ui.card(this);
        bundledCard.addView(Ui.title(this, "BandLink 手環 App"));
        bundledCard.setVisibility(bundled.isEmpty() ? View.GONE : View.VISIBLE);
        bundledList = new LinearLayout(this);
        bundledList.setOrientation(LinearLayout.VERTICAL);
        bundledCard.addView(bundledList);
        col.addView(bundledCard, Ui.stacked(this));

        final LinearLayout bandCard = Ui.card(this);
        bandCard.addView(Ui.title(this, "第三方 App"));
        onBand = new LinearLayout(this);
        onBand.setOrientation(LinearLayout.VERTICAL);
        bandCard.addView(onBand);
        final LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(0, Ui.dp(this, 14), 0, 0);
        buttons.addView(Ui.pillButton(this, "重新整理", false, v -> app.wearApps().refreshList()));
        final View gap = new View(this);
        buttons.addView(gap, new LinearLayout.LayoutParams(Ui.dp(this, 10), 1));
        buttons.addView(Ui.pillButton(this, "從檔案安裝", false, v -> pickFile()));
        bandCard.addView(buttons);
        col.addView(bandCard, Ui.stacked(this));

    }

    @Override
    public void onBandChanged() {
        super.onBandChanged();
        if (bundledList == null) {
            return;
        }
        final WearAppFeature w = app.wearApps();
        final StringBuilder sig = new StringBuilder();
        sig.append(band.isConnected()).append(w.listLoaded()).append(w.installState()).append(w.installMessage())
                .append(w.messageLog().size());
        for (final WearAppFeature.App a : w.apps()) {
            sig.append(a.id).append(',');
        }
        final List<String> msgs = w.messageLog();
        if (!msgs.isEmpty()) {
            sig.append(msgs.get(msgs.size() - 1));
        }
        if (sig.toString().equals(rendered)) {
            return;
        }
        rendered = sig.toString();
        renderInstall(w);
        renderBundled(w);
        renderOnBand(w);
    }

    // ------------------------------------------------------------------ rendering

    private void renderInstall(final WearAppFeature w) {
        installCard.removeAllViews();
        if (w.installState() == WearAppFeature.InstallState.IDLE) {
            installCard.setVisibility(View.GONE);
            return;
        }
        installCard.setVisibility(View.VISIBLE);
        if (w.installState() != WearAppFeature.InstallState.IDLE) {
            installCard.addView(Ui.title(this, "安裝"));
            installCard.addView(Ui.subtitle(this, w.installMessage()));
            if (w.installState() == WearAppFeature.InstallState.DONE
                    || w.installState() == WearAppFeature.InstallState.FAILED) {
                final TextView ok = Ui.pillButton(this, "好", false, v -> w.clearInstallResult());
                final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, Ui.dp(this, 12), 0, 0);
                installCard.addView(ok, lp);
            }
        }
    }

    private void renderBundled(final WearAppFeature w) {
        bundledList.removeAllViews();
        if (bundled.isEmpty()) {
            bundledList.addView(note("目前沒有 BandLink 做的手環 App"));
        }
        for (final Bundled b : bundled) {
            final boolean installed = w.isInstalled(b.pkg);
            final LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
            final ImageView icon = new ImageView(this);
            icon.setImageBitmap(asset(b.icon));
            row.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
            final LinearLayout text = new LinearLayout(this);
            text.setOrientation(LinearLayout.VERTICAL);
            text.setPadding(Ui.dp(this, 14), 0, 0, 0);
            text.addView(Ui.text(this, b.name + (b.phone ? "  ⇄" : ""), 16, Ui.TEXT));
            final TextView d = Ui.text(this, b.description, 12, Ui.TEXT_DIM);
            d.setPadding(0, Ui.dp(this, 2), 0, 0);
            text.addView(d);
            row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final TextView state = Ui.text(this, installed ? "已安裝" : "安裝", 14, installed ? Ui.TEXT_DIM : Ui.TEXT);
            state.setPadding(Ui.dp(this, 10), 0, 0, 0);
            row.addView(state);
            Ui.pressable(row, v -> confirmBundled(b, installed));
            bundledList.addView(row);
        }
    }

    private void renderOnBand(final WearAppFeature w) {
        onBand.removeAllViews();
        if (!band.isConnected()) {
            onBand.addView(note("手環沒有連線"));
            return;
        }
        if (!w.listLoaded()) {
            onBand.addView(note("讀取中…"));
            return;
        }
        if (w.apps().isEmpty()) {
            onBand.addView(note("手環上還沒有第三方 App。自己做或下載的手環 App（.rpk）可以用「從檔案安裝」裝上去。"));
            return;
        }
        for (final WearAppFeature.App a : w.apps()) {
            final LinearLayout row = Rows.row(this, a.name, null, null);
            row.setOnLongClickListener(v -> {
                Rows.dialog(this).setTitle("刪除 " + a.name + "？")
                        .setMessage("會從手環移除這個 App 和它存的資料。")
                        .setPositiveButton("刪除", (dlg, which) -> w.delete(a))
                        .setNegativeButton("取消", null)
                        .show();
                return true;
            });
            onBand.addView(row);
        }
    }

    private TextView note(final String s) {
        final TextView t = Ui.text(this, s, 14, Ui.TEXT_DIM);
        t.setPadding(0, Ui.dp(this, 12), 0, 0);
        return t;
    }

    // ------------------------------------------------------------------ install

    private void confirmBundled(final Bundled b, final boolean installed) {
        final byte[] bytes;
        try {
            bytes = readAsset("bandapps/" + b.file);
        } catch (final IOException e) {
            toast("讀不到內建檔案：" + e.getMessage());
            return;
        }
        confirmInstall(bytes, RpkFile.parse(bytes), installed);
    }

    private void confirmInstall(final byte[] bytes, final RpkFile info, final boolean installed) {
        if (!info.valid) {
            toast(info.error);
            return;
        }
        if (!band.isConnected()) {
            toast("手環沒有連線");
            return;
        }
        Rows.dialog(this).setTitle((installed ? "重新安裝 " : "安裝 ") + info.name + "？")
                .setMessage(info.id + "　v" + info.versionName + "　" + (bytes.length / 1024) + " KB\n\n"
                        + "Band 11 還沒證實能裝第三方 App。手環如果拒絕，會顯示原因；裝好後在手環的 App 列表裡找。")
                .setPositiveButton("安裝到手環", (d, w) -> {
                    final String why = app.wearApps().install(bytes, info);
                    if (why != null) {
                        toast(why);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void pickFile() {
        final Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, REQ_OPEN);
    }

    @Override
    protected void onActivityResult(final int requestCode, final int resultCode, final Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_OPEN || resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        final Uri uri = data.getData();
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) {
                toast("打不開檔案");
                return;
            }
            final byte[] bytes = readStream(in);
            final RpkFile info = RpkFile.parse(bytes);
            confirmInstall(bytes, info, info.valid && app.wearApps().isInstalled(info.id));
        } catch (final IOException e) {
            toast("讀檔失敗：" + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ assets

    private void loadBundled() {
        try {
            final JSONArray a = new JSONArray(new String(readAsset("bandapps/index.json"), StandardCharsets.UTF_8));
            for (int i = 0; i < a.length(); i++) {
                final JSONObject o = a.getJSONObject(i);
                final Bundled b = new Bundled();
                b.pkg = o.getString("package");
                b.name = o.getString("name");
                b.description = o.optString("description");
                b.file = o.getString("file");
                b.icon = o.optString("icon");
                b.phone = o.optBoolean("phone");
                b.versionCode = o.optInt("versionCode", 1);
                bundled.add(b);
            }
        } catch (final IOException | JSONException e) {
            toast("內建 App 清單讀取失敗");
        }
    }

    private Bitmap asset(final String name) {
        try {
            final byte[] b = readAsset("bandapps/" + name);
            return BitmapFactory.decodeByteArray(b, 0, b.length);
        } catch (final IOException e) {
            return null;
        }
    }

    private byte[] readAsset(final String path) throws IOException {
        try (InputStream in = getAssets().open(path)) {
            return readStream(in);
        }
    }

    private static byte[] readStream(final InputStream in) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        final byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private void toast(final String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}

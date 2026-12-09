package tw.bandlink;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import tw.bandlink.features.BuiltinFaces;
import tw.bandlink.features.WatchfaceFeature;
import tw.bandlink.ui.FaceThumbView;
import tw.bandlink.ui.ThinBarView;
import tw.bandlink.ui.Ui;
import tw.bandlink.xiaomi.WatchfaceFile;

/**
 * Watchface market: the faces on the band (tap to switch, long-press to delete) and the faces
 * bundled with the app by category (tap for details and install). Every install and delete asks
 * first; nothing touches the band without the user's tap.
 */
public class WatchfaceActivity extends BaseActivity {
    private static final int REQ_OPEN = 10;
    private static final String NL = System.lineSeparator();

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    private BuiltinFaces builtin;
    private TextView mineTitle;
    private TextView mineSub;
    private LinearLayout mineRow;
    private LinearLayout catalog;
    private LinearLayout installCard;
    private TextView installText;
    private ThinBarView installBar;
    private String mineSignature = "";
    private TextView factoryButton;
    private TextView oldButton;
    private final Map<String, View> catalogViews = new HashMap<>();

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        builtin = app.builtinFaces();
        final LinearLayout col = buildSubpage("錶盤市場");

        // progress of a running install, shown on top while active
        installCard = Ui.card(this);
        installText = Ui.text(this, "", 15, Ui.TEXT);
        installCard.addView(installText);
        installBar = new ThinBarView(this);
        final LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 3));
        bLp.setMargins(0, Ui.dp(this, 14), 0, 0);
        installCard.addView(installBar, bLp);
        installCard.setVisibility(View.GONE);
        Ui.pressable(installCard, v -> app.watchfaces().clearInstallResult());
        col.addView(installCard, Ui.stacked(this));

        // faces on the band
        final LinearLayout mine = Ui.card(this);
        mineTitle = Ui.title(this, "我的錶盤");
        final TextView refresh = Ui.text(this, "•••", 18, Ui.TEXT);
        Ui.pressable(refresh, v -> {
            if (band.isConnected()) {
                app.watchfaces().refreshList();
                toast("重新讀取手環上的錶盤");
            }
        });
        mine.addView(header(mineTitle, refresh));
        mineSub = Ui.subtitle(this, "");
        mine.addView(mineSub);
        mineRow = new LinearLayout(this);
        mineRow.setOrientation(LinearLayout.HORIZONTAL);
        mine.addView(scroller(mineRow));
        factoryButton = Ui.pillButton(this, "刪除所有原廠錶盤", false, v -> confirmDeleteFactory());
        final LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.setMargins(0, Ui.dp(this, 16), 0, 0);
        mine.addView(factoryButton, fLp);
        oldButton = Ui.pillButton(this, "刪除舊版 BandLink 錶盤", false, v -> confirmDeleteOld());
        final LinearLayout.LayoutParams oLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        oLp.setMargins(0, Ui.dp(this, 10), 0, 0);
        mine.addView(oldButton, oLp);
        col.addView(mine, Ui.stacked(this));

        // bundled faces by category
        catalog = new LinearLayout(this);
        catalog.setOrientation(LinearLayout.VERTICAL);
        col.addView(catalog);
        for (final Map.Entry<String, List<BuiltinFaces.Entry>> cat : builtin.byCategory().entrySet()) {
            final LinearLayout card = Ui.card(this);
            final TextView t = Ui.title(this, cat.getKey() + " (" + cat.getValue().size() + ")");
            card.addView(header(t, Ui.text(this, "•••", 18, Ui.TEXT_DIM)));
            final LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (final BuiltinFaces.Entry e : cat.getValue()) {
                final View thumbView = thumb(e.name, builtin.preview(e.id), false, v -> showDetails(e), null);
                catalogViews.put(e.id, thumbView);
                row.addView(thumbView);
            }
            card.addView(scroller(row));
            catalog.addView(card, Ui.stacked(this));
        }

        // install from a file
        final LinearLayout fileCard = Ui.card(this);
        fileCard.addView(Ui.title(this, "從檔案安裝"));
        fileCard.addView(Ui.subtitle(this, "選一個 Band 11 用的錶盤 .bin 檔。不要裝 Band 10 或其他型號的錶盤。"));
        final TextView pick = Ui.pillButton(this, "選擇檔案", false, v -> pickFile());
        final LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pLp.setMargins(0, Ui.dp(this, 16), 0, 0);
        fileCard.addView(pick, pLp);
        col.addView(fileCard, Ui.stacked(this));

    }

    @Override
    protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }

    // ------------------------------------------------------------------ views

    private LinearLayout header(final TextView title, final View right) {
        final LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        h.addView(right);
        return h;
    }

    private HorizontalScrollView scroller(final LinearLayout row) {
        final HorizontalScrollView s = new HorizontalScrollView(this);
        s.setHorizontalScrollBarEnabled(false);
        s.setPadding(0, Ui.dp(this, 18), 0, 0);
        s.setClipToPadding(false);
        s.addView(row);
        return s;
    }

    private View thumb(final String name, final Bitmap preview, final boolean active,
                       final View.OnClickListener click, final View.OnLongClickListener longClick) {
        return thumbView(this, name, preview, active, click, longClick);
    }

    /** A pill preview with the name under it; shared with the main screen. */
    static View thumbView(final Context c, final String name, final Bitmap preview, final boolean active,
                          final View.OnClickListener click, final View.OnLongClickListener longClick) {
        final LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        final FaceThumbView face = new FaceThumbView(c);
        face.setFace(preview, active, preview == null ? name : "");
        box.addView(face, new LinearLayout.LayoutParams(Ui.dp(c, 64), ViewGroup.LayoutParams.WRAP_CONTENT));
        final TextView t = Ui.text(c, name, 13, active ? Ui.TEXT : Ui.TEXT_DIM);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(0, Ui.dp(c, 10), 0, 0);
        box.addView(t, new LinearLayout.LayoutParams(Ui.dp(c, 84), ViewGroup.LayoutParams.WRAP_CONTENT));
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(c, 84), ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, Ui.dp(c, 8), 0);
        box.setLayoutParams(lp);
        Ui.pressable(box, click);
        if (longClick != null) {
            box.setOnLongClickListener(longClick);
        }
        return box;
    }

    // ------------------------------------------------------------------ render

    @Override
    public void onBandChanged() {
        if (mineRow == null) {
            return;
        }
        final WatchfaceFeature wf = app.watchfaces();
        mineTitle.setText(wf.listLoaded() ? "我的錶盤 (" + wf.faces().size() + ")" : "我的錶盤");
        if (!band.isConnected()) {
            mineSub.setText("手環沒有連線");
        } else if (!wf.listLoaded()) {
            mineSub.setText("讀取中…");
        } else {
            mineSub.setText("長按切換或刪除");
        }
        final int factory = wf.listLoaded() ? wf.deletableFactoryFaces().size() : 0;
        factoryButton.setVisibility(factory > 0 ? View.VISIBLE : View.GONE);
        factoryButton.setText(wf.deletesPending() > 0 ? "刪除中…（剩 " + wf.deletesPending() + " 個）"
                : "刪除所有原廠錶盤（" + factory + "）");
        final int old = wf.listLoaded() ? oldFaces().size() : 0;
        oldButton.setVisibility(old > 0 && wf.deletesPending() == 0 ? View.VISIBLE : View.GONE);
        oldButton.setText("刪除舊版 BandLink 錶盤（" + old + "）");
        final String sig = signature(wf);
        if (!sig.equals(mineSignature)) {
            mineSignature = sig;
            markCatalog(wf);
            mineRow.removeAllViews();
            for (final WatchfaceFeature.Face f : wf.faces()) {
                mineRow.addView(thumb(f.name, builtin.preview(f.id), f.active, v -> showMine(f), v -> {
                    mineActions(f);
                    return true;
                }));
            }
        }

        final WatchfaceFeature.InstallState s = wf.installState();
        installCard.setVisibility(s == WatchfaceFeature.InstallState.IDLE ? View.GONE : View.VISIBLE);
        installText.setText(wf.installMessage()
                + (s == WatchfaceFeature.InstallState.DONE || s == WatchfaceFeature.InstallState.FAILED ? "（點一下關閉）" : ""));
        installText.setTextColor(s == WatchfaceFeature.InstallState.FAILED ? Ui.ACCENT : Ui.TEXT);
        installBar.setFraction(s == WatchfaceFeature.InstallState.DONE ? 1f : wf.progress() / 100f);
    }

    /** Outline the active face and tick the installed ones in the bundled catalog. */
    private void markCatalog(final WatchfaceFeature wf) {
        for (final Map.Entry<String, View> e : catalogViews.entrySet()) {
            final WatchfaceFeature.Face f = onBand(e.getKey());
            final LinearLayout box = (LinearLayout) e.getValue();
            ((FaceThumbView) box.getChildAt(0)).setFace(builtin.preview(e.getKey()), f != null && f.active, "");
            final BuiltinFaces.Entry entry = builtin.get(e.getKey());
            final TextView name = (TextView) box.getChildAt(1);
            name.setText(entry.name + (f != null ? " ✓" : ""));
            name.setTextColor(f != null ? Ui.TEXT : Ui.TEXT_DIM);
        }
    }

    private static String signature(final WatchfaceFeature wf) {
        final StringBuilder sb = new StringBuilder(wf.listLoaded() ? "L" : "-");
        for (final WatchfaceFeature.Face f : wf.faces()) {
            sb.append('|').append(f.id).append(f.active ? '*' : ' ');
        }
        return sb.toString();
    }

    private WatchfaceFeature.Face onBand(final String id) {
        for (final WatchfaceFeature.Face f : app.watchfaces().faces()) {
            if (f.id.equals(id)) {
                return f;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ details / install

    private void showDetails(final BuiltinFaces.Entry e) {
        final LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        final int p = Ui.dp(this, 20);
        v.setPadding(p, p, p, Ui.dp(this, 8));
        final FaceThumbView big = new FaceThumbView(this);
        final WatchfaceFeature.Face installed = onBand(e.id);
        big.setFace(builtin.preview(e.id), installed != null && installed.active, "");
        v.addView(big, new LinearLayout.LayoutParams(Ui.dp(this, 120), ViewGroup.LayoutParams.WRAP_CONTENT));
        final TextView d = Ui.text(this, e.description + "\n\n" + e.category + "・"
                + String.format(Locale.ROOT, "%.0f KB", e.size / 1024f) + "・id " + e.id
                + (installed != null ? "\n已裝在手環上" : ""), 14, Ui.TEXT_DIM);
        d.setPadding(0, Ui.dp(this, 16), 0, 0);
        v.addView(d, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (!e.legend.isEmpty()) {
            final TextView lt = Ui.text(this, "圖例", 15, Ui.TEXT);
            lt.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 6));
            v.addView(lt, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            for (final String[] item : e.legend) {
                final LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
                final TextView sym = Ui.text(this, item[0], 14, Ui.TEXT);
                row.addView(sym, new LinearLayout.LayoutParams(Ui.dp(this, 92), ViewGroup.LayoutParams.WRAP_CONTENT));
                row.addView(Ui.text(this, item[1], 14, Ui.TEXT_DIM),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                v.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }

        final android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(v);
        final AlertDialog.Builder b = dialog().setTitle(e.name).setView(sv).setNegativeButton("關閉", null);
        if (installed != null) {
            if (!installed.active) {
                b.setPositiveButton("切換到這款", (dlg, w) -> {
                    app.watchfaces().setActive(installed);
                    toast("切換到 " + installed.name);
                });
            }
        } else {
            b.setPositiveButton("安裝到手環", (dlg, w) -> loadBuiltin(e));
        }
        b.show();
    }

    private void loadBuiltin(final BuiltinFaces.Entry e) {
        if (!band.isConnected()) {
            toast("請先連上手環");
            return;
        }
        io.execute(() -> {
            try {
                final byte[] bytes = builtin.bytes(e.id);
                final WatchfaceFile info = WatchfaceFile.inspect(bytes);
                main.post(() -> confirmInstall(bytes, info, true));
            } catch (final IOException ex) {
                main.post(() -> toast("讀不到內建錶盤：" + ex.getMessage()));
            }
        });
    }

    private void confirmInstall(final byte[] bytes, final WatchfaceFile info, final boolean builtinFace) {
        if (isFinishing()) {
            return;
        }
        if (!info.valid) {
            toast("不是可安裝的錶盤檔：" + info.error);
            return;
        }
        if (info.id == null) {
            toast("這個錶盤檔（" + info.format + "）沒有 id，目前不支援安裝");
            return;
        }
        final String warn = builtinFace
                ? "這是 BandLink 自己編譯的錶盤，格式照 Band 10 的研究做，Band 11 還沒驗證過。"
                + "萬一錶盤畫面異常，在手環上長按錶盤切回內建錶盤再刪掉這款；最糟可能要重開手環。"
                : "確定這是 Band 11 用的錶盤嗎？裝錯型號的錶盤可能讓手環當機。";
        final String msg = String.format(Locale.ROOT, "名稱：%s\nid：%s\n大小：%.1f KB\n\n%s\n\n上傳時請讓手環留在手機旁邊。",
                info.name == null || info.name.isEmpty() ? "（沒有名稱）" : info.name, info.id, bytes.length / 1024f, warn);
        dialog().setTitle("安裝錶盤到手環？")
                .setMessage(msg)
                .setPositiveButton("安裝", (d, w) -> {
                    final String err = app.watchfaces().install(bytes, info);
                    if (err != null) {
                        toast(err);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** Tap on a face on the band: the catalog details if it is one of ours, else a short info box. */
    private void showMine(final WatchfaceFeature.Face f) {
        final BuiltinFaces.Entry e = builtin.get(f.id);
        if (e != null) {
            showDetails(e);
            return;
        }
        final String kind = WatchfaceFeature.isOurs(f) ? "舊版 BandLink 錶盤（已不在錶盤市場）" : "原廠或其他來源的錶盤";
        final AlertDialog.Builder b = dialog().setTitle(f.name)
                .setMessage(kind + NL + NL + "id：" + f.id + (f.active ? NL + "使用中" : ""))
                .setNegativeButton("關閉", null);
        if (!f.active) {
            b.setPositiveButton("切換到這款", (dlg, w) -> {
                app.watchfaces().setActive(f);
                toast("切換到 " + f.name);
            });
        }
        b.show();
    }

    /** Long press on a face on the band: switch to it or delete it. */
    private void mineActions(final WatchfaceFeature.Face f) {
        final String[] items = {"切換到這款", "刪除"};
        dialog().setTitle(f.name)
                .setItems(items, (dlg, which) -> {
                    if (which == 0) {
                        if (f.active) {
                            toast("已經在使用這款");
                        } else {
                            app.watchfaces().setActive(f);
                            toast("切換到 " + f.name);
                        }
                    } else {
                        confirmDelete(f);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmDelete(final WatchfaceFeature.Face f) {
        if (!f.canDelete) {
            toast("內建錶盤不能刪除");
            return;
        }
        if (f.active) {
            toast("使用中的錶盤不能刪除，請先切換到別的錶盤");
            return;
        }
        dialog().setTitle("刪除錶盤？")
                .setMessage("要從手環刪除「" + f.name + "」嗎？\n\nid：" + f.id + "\n刪除後要重新安裝才會回來。")
                .setPositiveButton("刪除", (d, w) -> {
                    final String err = app.watchfaces().delete(f);
                    toast(err != null ? err : "已送出刪除");
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** BandLink faces on the band that are no longer in the bundled catalog (not the active one). */
    private List<WatchfaceFeature.Face> oldFaces() {
        final List<WatchfaceFeature.Face> out = new java.util.ArrayList<>();
        for (final WatchfaceFeature.Face f : app.watchfaces().faces()) {
            if (WatchfaceFeature.isOurs(f) && builtin.get(f.id) == null && f.canDelete && !f.active) {
                out.add(f);
            }
        }
        return out;
    }

    private void confirmDeleteOld() {
        final WatchfaceFeature wf = app.watchfaces();
        if (!band.isConnected() || wf.deletesPending() > 0) {
            return;
        }
        final List<WatchfaceFeature.Face> list = oldFaces();
        if (list.isEmpty()) {
            toast("沒有舊版錶盤");
            return;
        }
        final StringBuilder names = new StringBuilder();
        for (final WatchfaceFeature.Face f : list) {
            names.append("・").append(f.name).append(NL);
        }
        dialog().setTitle("刪除舊版 BandLink 錶盤？")
                .setMessage("這 " + list.size() + " 個已經不在錶盤市場，會從手環刪除：" + NL + NL + names
                        + NL + "使用中的錶盤不會刪。")
                .setPositiveButton("全部刪除", (d, w) -> {
                    wf.deleteAll(list);
                    toast("開始刪除");
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmDeleteFactory() {
        final WatchfaceFeature wf = app.watchfaces();
        if (!band.isConnected() || wf.deletesPending() > 0) {
            return;
        }
        final List<WatchfaceFeature.Face> list = wf.deletableFactoryFaces();
        if (list.isEmpty()) {
            toast("沒有可以刪除的原廠錶盤");
            return;
        }
        final StringBuilder names = new StringBuilder();
        for (final WatchfaceFeature.Face f : list) {
            names.append("・").append(f.name).append(NL);
        }
        int locked = 0;
        for (final WatchfaceFeature.Face f : wf.faces()) {
            if (!WatchfaceFeature.isOurs(f) && !f.canDelete) {
                locked++;
            }
        }
        final String msg = "會從手環刪除這 " + list.size() + " 個原廠錶盤：" + NL + NL + names
                + NL + "刪除後要用 Mi Fitness 才裝得回來。"
                + (locked > 0 ? NL + "另外有 " + locked + " 個是韌體內建、手環不允許刪除，會保留。" : "")
                + NL + "使用中的錶盤不會刪；BandLink 的錶盤也不會動。";
        dialog().setTitle("刪除所有原廠錶盤？")
                .setMessage(msg)
                .setPositiveButton("全部刪除", (d, w) -> {
                    wf.deleteAll(list);
                    toast("開始刪除");
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ------------------------------------------------------------------ file install

    private void pickFile() {
        if (!band.isConnected()) {
            toast("請先連上手環");
            return;
        }
        app.watchfaces().clearInstallResult();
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
        io.execute(() -> {
            try {
                final byte[] bytes = readAll(uri);
                final WatchfaceFile info = WatchfaceFile.inspect(bytes);
                main.post(() -> confirmInstall(bytes, info, false));
            } catch (final IOException e) {
                main.post(() -> toast("讀不到檔案：" + e.getMessage()));
            }
        });
    }

    private byte[] readAll(final Uri uri) throws IOException {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) {
                throw new IOException("無法開啟");
            }
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > WatchfaceFile.MAX_SIZE) {
                    throw new IOException("檔案太大（超過 16 MB）");
                }
            }
            return out.toByteArray();
        }
    }

    private AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
    }

    private void toast(final String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}

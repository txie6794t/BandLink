package tw.bandlink;

import android.Manifest;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import tw.bandlink.features.WeatherFeature;
import tw.bandlink.ui.DotMatrixView;
import tw.bandlink.ui.Rows;
import tw.bandlink.ui.Ui;
import tw.bandlink.weather.Locator;
import tw.bandlink.weather.OpenMeteo;
import tw.bandlink.weather.SavedPlace;
import tw.bandlink.weather.WeatherCodes;
import tw.bandlink.weather.WeatherData;

/**
 * Weather places and weather. The band gets the weather where the phone is (auto) or one saved city;
 * any saved city can be viewed here without changing that. Below: now, the next 24 hours and 7 days.
 */
public class WeatherActivity extends BaseActivity {
    private static final String[] WEEK = {"日", "一", "二", "三", "四", "五", "六"};
    private static final String[] DIRS = {"北", "東北", "東", "東南", "南", "西南", "西", "西北"};
    private static final int REQ_LOCATION = 31;
    private static final int REQ_BACKGROUND = 32;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService net = Executors.newSingleThreadExecutor();

    private LinearLayout places;
    private LinearLayout weather;
    private EditText searchField;
    private TextView searchStatus;
    private LinearLayout searchResults;
    /** Place shown below the list: SavedPlace.AUTO or a saved place's key. */
    private String viewKey;
    private String rendered = "";
    /** Place shown on the weather page; shared with the places page, which picks it. */
    private static String lastViewKey;
    /** Opened as the places page (list, add, which one the band uses) instead of the weather page. */
    private boolean placesMode;
    private boolean built;
    private final TextView[] placeTileSub = new TextView[1];
    private final TextView[] refreshTileSub = new TextView[1];
    static final String EXTRA_PLACES = "places";

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        placesMode = getIntent().getBooleanExtra(EXTRA_PLACES, false);
        final LinearLayout col = buildSubpage(placesMode ? "地點" : "天氣");
        final WeatherFeature w = app.weather();
        viewKey = lastViewKey != null ? lastViewKey : w.hasSource() ? w.sourceKey() : SavedPlace.AUTO;
        built = true;
        if (!placesMode) {
            col.addView(Ui.row(this,
                    Ui.tile(this, "地點", "", R.drawable.ic_weather, placeTileSub, v -> startActivity(
                            new Intent(this, WeatherActivity.class).putExtra(EXTRA_PLACES, true))),
                    Ui.tile(this, "更新", "", R.drawable.ic_refresh, refreshTileSub, v -> {
                        if (viewKey.equals(app.weather().sourceKey()) || viewingAuto()) {
                            app.weather().refresh(true);
                        } else {
                            final SavedPlace p = viewedPlace();
                            if (p != null) {
                                app.weather().view(p, true);
                            }
                        }
                        toast("更新中");
                    })), Ui.stacked(this));
            weather = new LinearLayout(this);
            weather.setOrientation(LinearLayout.VERTICAL);
            col.addView(weather);
            return;
        }

        final LinearLayout placesCard = Ui.card(this);
        placesCard.addView(Ui.title(this, "地點"));
        placesCard.addView(Ui.subtitle(this, "長按設成手環的地點或刪除"));
        places = new LinearLayout(this);
        places.setOrientation(LinearLayout.VERTICAL);
        places.setPadding(0, Ui.dp(this, 8), 0, 0);
        placesCard.addView(places);
        col.addView(placesCard, Ui.stacked(this));

        final LinearLayout addCard = Ui.card(this);
        addCard.addView(Ui.title(this, "新增地點"));
        searchStatus = Ui.subtitle(this, "");
        addCard.addView(searchStatus);
        final LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, Ui.dp(this, 14), 0, 0);
        searchField = new EditText(this);
        searchField.setHint("輸入城市");
        searchField.setHintTextColor(Ui.TEXT_FAINT);
        searchField.setTextColor(Ui.TEXT);
        searchField.setTextSize(16);
        searchField.setSingleLine(true);
        searchField.setInputType(InputType.TYPE_CLASS_TEXT);
        searchField.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchField.setBackground(Ui.rounded(Ui.CARD_RAISED, Ui.dp(this, 16)));
        final int ph = Ui.dp(this, 16);
        final int pv = Ui.dp(this, 13);
        searchField.setPadding(ph, pv, ph, pv);
        searchField.setOnEditorActionListener((v, id, e) -> {
            search();
            return true;
        });
        bar.addView(searchField, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final View gap = new View(this);
        bar.addView(gap, new LinearLayout.LayoutParams(Ui.dp(this, 10), 1));
        bar.addView(Ui.pillButton(this, "搜尋", true, v -> search()));
        addCard.addView(bar);
        searchResults = new LinearLayout(this);
        searchResults.setOrientation(LinearLayout.VERTICAL);
        addCard.addView(searchResults);
        col.addView(addCard, Ui.stacked(this));
    }

    @Override
    protected void onResume() {
        if (lastViewKey != null && !lastViewKey.equals(viewKey)) {
            viewKey = lastViewKey;
            rendered = "";
        }
        super.onResume();
        final WeatherFeature w = app.weather();
        if (w.hasSource()) {
            w.refreshIfOlder(15 * 60);
        }
    }

    @Override
    protected void onDestroy() {
        net.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onBandChanged() {
        if (!built) {
            return;
        }
        final WeatherFeature w = app.weather();
        final SavedPlace viewed = viewedPlace();
        final WeatherData d = dataFor(viewed);
        final String state = viewKey + "|" + w.sourceKey() + "|" + w.sourceName() + "|" + w.updating() + "|"
                + w.error() + "|" + (d == null ? 0 : d.fetchedAt) + "|" + band.prefs().savedPlaces().size() + "|"
                + Locator.hasPermission(this) + Locator.hasBackgroundPermission(this) + "|"
                + (viewed == null ? "" : w.viewing(viewed.key()) + w.viewError(viewed.key())) + "|" + w.pushedAt();
        if (state.equals(rendered)) {
            return;
        }
        rendered = state;
        if (placesMode) {
            renderPlaces(w);
            return;
        }
        placeTileSub[0].setText(viewed == null ? "還沒定位" : viewed.name + (viewingAuto() ? "（目前位置）" : "")
                + (viewKey.equals(w.sourceKey()) ? "\n手環用這裡" : "\n手環用 " + w.sourceName()));
        refreshTileSub[0].setText(d == null ? "還沒有資料" : "上次 " + fmt("HH:mm", d.fetchedAt));
        renderWeather(w, viewed, d);
    }

    // ------------------------------------------------------------------ places

    private boolean viewingAuto() {
        return SavedPlace.AUTO.equals(viewKey);
    }

    /** The saved place being viewed, or the last auto place; null if auto has never found one. */
    private SavedPlace viewedPlace() {
        if (viewingAuto()) {
            return band.prefs().autoPlace();
        }
        for (final SavedPlace p : band.prefs().savedPlaces()) {
            if (p.key().equals(viewKey)) {
                return p;
            }
        }
        viewKey = SavedPlace.AUTO;
        return band.prefs().autoPlace();
    }

    private WeatherData dataFor(final SavedPlace p) {
        final WeatherFeature w = app.weather();
        if (viewKey.equals(w.sourceKey())) {
            return w.latest();
        }
        return p == null ? null : w.cached(p.key());
    }

    private void renderPlaces(final WeatherFeature w) {
        places.removeAllViews();
        final String source = w.sourceKey();
        final SavedPlace auto = band.prefs().autoPlace();
        String autoHint = "自動定位，跟著手機走";
        if (!Locator.hasPermission(this)) {
            autoHint = "還沒有定位權限";
        }
        places.addView(placeRow("📍 目前位置", auto != null ? auto.name : "—", autoHint,
                SavedPlace.AUTO.equals(source), viewingAuto(), v -> view(SavedPlace.AUTO),
                v -> autoMenu()));
        for (final SavedPlace p : band.prefs().savedPlaces()) {
            places.addView(placeRow(p.name, "", null, p.key().equals(source), p.key().equals(viewKey),
                    v -> view(p.key()), v -> placeMenu(p)));
        }
        if (!Locator.hasPermission(this)) {
            places.addView(note("要自動偵測所在縣市，請允許 BandLink 使用「大概位置」。"));
            places.addView(button("允許定位", v -> requestPermissions(new String[]{
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION)));
        } else if (!Locator.hasBackgroundPermission(this) && band.prefs().weatherAuto()) {
            places.addView(note("App 在背景時也要跟著換地點，位置權限要選「一律允許」。"));
            places.addView(button("背景也定位", v -> requestPermissions(new String[]{
                    Manifest.permission.ACCESS_BACKGROUND_LOCATION}, REQ_BACKGROUND)));
        }
    }

    private View placeRow(final String title, final String value, final String hint, final boolean isSource,
                          final boolean isViewed, final View.OnClickListener click, final View.OnClickListener menu) {
        final LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        final int p = Ui.dp(this, 14);
        row.setPadding(p, Ui.dp(this, 12), p, Ui.dp(this, 12));
        row.setBackground(Ui.rounded(isViewed ? Ui.CARD_RAISED : 0x00000000, Ui.dp(this, 16)));
        final LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(Ui.text(this, title, 16, Ui.TEXT));
        if (hint != null) {
            final TextView h = Ui.text(this, hint, 12, Ui.TEXT_DIM);
            h.setPadding(0, Ui.dp(this, 2), 0, 0);
            left.addView(h);
        }
        row.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (!value.isEmpty()) {
            row.addView(Ui.text(this, value, 16, Ui.TEXT));
        }
        if (isSource) {
            final TextView tag = Ui.text(this, "手環", 12, Ui.BG);
            tag.setBackground(Ui.rounded(Ui.ACCENT, Ui.dp(this, 10)));
            tag.setPadding(Ui.dp(this, 8), Ui.dp(this, 2), Ui.dp(this, 8), Ui.dp(this, 2));
            tag.setTextColor(0xFFFFFFFF);
            final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(Ui.dp(this, 10), 0, 0, 0);
            row.addView(tag, lp);
        }
        Ui.pressable(row, click);
        row.setOnLongClickListener(v -> {
            menu.onClick(v);
            return true;
        });
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(this, 4), 0, 0);
        row.setLayoutParams(lp);
        return row;
    }

    private TextView note(final String s) {
        final TextView t = Ui.text(this, s, 13, Ui.TEXT_DIM);
        t.setPadding(0, Ui.dp(this, 14), 0, 0);
        return t;
    }

    private View button(final String label, final View.OnClickListener click) {
        final TextView b = Ui.pillButton(this, label, true, click);
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(this, 10), 0, 0);
        b.setLayoutParams(lp);
        return b;
    }

    private void view(final String key) {
        viewKey = key;
        lastViewKey = key;
        final SavedPlace p = viewedPlace();
        if (p != null && !viewKey.equals(app.weather().sourceKey())) {
            app.weather().view(p, false);
        }
        if (placesMode) {
            // picked: go back to the weather page, which now shows this place
            finish();
            return;
        }
        onBandChanged();
    }

    private void autoMenu() {
        if (app.weather().sourceKey().equals(SavedPlace.AUTO)) {
            Rows.dialog(this).setTitle("目前位置")
                    .setItems(new String[]{"重新定位"}, (d, which) -> app.weather().refresh(true))
                    .show();
            return;
        }
        Rows.dialog(this).setTitle("目前位置")
                .setItems(new String[]{"設成手環的地點（自動跟著手機）"}, (d, which) -> setBandAuto())
                .show();
    }

    private void placeMenu(final SavedPlace p) {
        final boolean isSource = p.key().equals(app.weather().sourceKey());
        final String[] items = isSource ? new String[]{"刪除"} : new String[]{"設成手環的地點", "刪除"};
        Rows.dialog(this).setTitle(p.name)
                .setItems(items, (d, which) -> {
                    if (!isSource && which == 0) {
                        setBandPlace(p);
                    } else {
                        deletePlace(p, isSource);
                    }
                })
                .show();
    }

    private void setBandAuto() {
        if (!Locator.hasPermission(this)) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
            return;
        }
        app.weather().useAuto();
        viewKey = SavedPlace.AUTO;
        lastViewKey = viewKey;
        toast("手環的天氣改成跟著手機所在縣市");
        onBandChanged();
    }

    private void setBandPlace(final SavedPlace p) {
        app.weather().usePlace(p);
        viewKey = p.key();
        lastViewKey = viewKey;
        toast("手環的天氣改成 " + p.name);
        onBandChanged();
    }

    private void deletePlace(final SavedPlace p, final boolean wasSource) {
        final List<SavedPlace> list = band.prefs().savedPlaces();
        list.removeIf(q -> q.key().equals(p.key()));
        band.prefs().setSavedPlaces(list);
        if (wasSource) {
            setBandAuto();
        }
        if (p.key().equals(viewKey)) {
            viewKey = SavedPlace.AUTO;
            lastViewKey = viewKey;
        }
        rendered = "";
        onBandChanged();
    }

    @Override
    public void onRequestPermissionsResult(final int requestCode, final String[] permissions, final int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ_LOCATION && Locator.hasPermission(this)) {
            if (!app.weather().hasSource() || viewingAuto()) {
                app.weather().useAuto();
            }
        } else if (requestCode == REQ_BACKGROUND && !Locator.hasBackgroundPermission(this)) {
            // Some phones only offer "allow all the time" on the app's own permission page.
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", getPackageName(), null)));
            toast("到「權限 → 位置」選「一律允許」");
        }
        rendered = "";
        onBandChanged();
    }

    // ------------------------------------------------------------------ search

    private void search() {
        final String q = searchField.getText().toString().trim();
        if (q.isEmpty()) {
            return;
        }
        final InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) {
            imm.hideSoftInputFromWindow(searchField.getWindowToken(), 0);
        }
        searchResults.removeAllViews();
        searchStatus.setText("搜尋中…");
        net.execute(() -> {
            try {
                final List<OpenMeteo.Place> found = OpenMeteo.searchCity(q);
                main.post(() -> showResults(found));
            } catch (final IOException e) {
                main.post(() -> searchStatus.setText("搜尋失敗：" + e.getMessage()));
            }
        });
    }

    private void showResults(final List<OpenMeteo.Place> found) {
        if (isFinishing()) {
            return;
        }
        searchResults.removeAllViews();
        if (found.isEmpty()) {
            searchStatus.setText("找不到，換個寫法試試（中文或英文都可以）");
            return;
        }
        searchStatus.setText("選一個加入：");
        for (final OpenMeteo.Place p : found) {
            final LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(Ui.rounded(Ui.CARD_RAISED, Ui.dp(this, 16)));
            final int pad = Ui.dp(this, 14);
            row.setPadding(pad, pad, pad, pad);
            row.addView(Ui.text(this, p.name, 16, Ui.TEXT));
            final TextView detail = Ui.text(this, p.detail, 13, Ui.TEXT_DIM);
            detail.setPadding(0, Ui.dp(this, 4), 0, 0);
            row.addView(detail);
            Ui.pressable(row, v -> addPlace(p));
            final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, Ui.dp(this, 8), 0, 0);
            searchResults.addView(row, lp);
        }
    }

    private void addPlace(final OpenMeteo.Place found) {
        final SavedPlace p = new SavedPlace(tw.bandlink.weather.CityName.simplify(found.name), found.lat, found.lon);
        final List<SavedPlace> list = band.prefs().savedPlaces();
        boolean have = false;
        for (final SavedPlace q : list) {
            have |= q.key().equals(p.key());
        }
        if (!have) {
            list.add(p);
            band.prefs().setSavedPlaces(list);
        }
        searchResults.removeAllViews();
        searchField.setText("");
        searchStatus.setText("已加入 " + p.name + "。長按它可以設成手環的地點。");
        if (!app.weather().hasSource()) {
            setBandPlace(p);
        } else {
            view(p.key());
        }
    }

    // ------------------------------------------------------------------ weather

    private void renderWeather(final WeatherFeature w, final SavedPlace p, final WeatherData d) {
        weather.removeAllViews();
        final boolean isSource = viewKey.equals(w.sourceKey());
        if (p == null) {
            final LinearLayout card = Ui.card(this);
            card.addView(Ui.title(this, "目前位置"));
            card.addView(Ui.subtitle(this, w.updating() ? "定位中…"
                    : !w.error().isEmpty() ? w.error()
                    : Locator.hasPermission(this) ? "還沒定位過。點「地點」，長按「目前位置」設成手環的地點就會開始定位。"
                    : "允許定位後就會自動偵測所在縣市。"));
            weather.addView(card, Ui.stacked(this));
            return;
        }

        // Now
        final LinearLayout now = Ui.card(this);
        now.addView(Ui.title(this, p.name + (viewingAuto() ? "（目前位置）" : "")));
        String sub;
        if (isSource && w.updating()) {
            sub = viewingAuto() ? "定位並更新中…" : "更新中…";
        } else if (isSource && !w.error().isEmpty()) {
            sub = w.error();
        } else if (!isSource && w.viewing(p.key())) {
            sub = "更新中…";
        } else if (!isSource && !w.viewError(p.key()).isEmpty()) {
            sub = w.viewError(p.key());
        } else if (d != null) {
            sub = "更新於 " + fmt("HH:mm", d.fetchedAt) + (isSource ? (w.pushedAt() > 0 ? "・手環用這裡・已送到手環" : "・手環用這裡")
                    : "・只在 App 看，手環不是用這裡");
        } else {
            sub = "";
        }
        now.addView(Ui.subtitle(this, sub));
        if (d != null) {
            final LinearLayout mid = new LinearLayout(this);
            mid.setOrientation(LinearLayout.HORIZONTAL);
            mid.setGravity(Gravity.BOTTOM);
            mid.setPadding(0, Ui.dp(this, 20), 0, Ui.dp(this, 14));
            final DotMatrixView temp = new DotMatrixView(this, 6f);
            temp.setText(d.current.temperature + "°");
            mid.addView(temp);
            String desc = WeatherCodes.label(d.current.wmoCode);
            if (!d.days.isEmpty()) {
                desc += "\n" + d.days.get(0).min + "° / " + d.days.get(0).max + "°";
            }
            final TextView dv = Ui.text(this, desc, 17, Ui.TEXT);
            dv.setPadding(Ui.dp(this, 16), 0, 0, 0);
            mid.addView(dv);
            now.addView(mid);
            now.addView(Rows.divider(this));
            final WeatherData.Current c = d.current;
            now.addView(Rows.row(this, "濕度", null, Ui.text(this, c.humidity + " %", 16, Ui.TEXT)));
            now.addView(Rows.row(this, "風", null, Ui.text(this,
                    dir(c.windDirection) + "風 " + Math.round(c.windKmh) + " km/h", 16, Ui.TEXT)));
            now.addView(Rows.row(this, "紫外線", null, Ui.text(this, uv(c.uvIndex), 16, Ui.TEXT)));
            if (c.aqi >= 0) {
                now.addView(Rows.row(this, "空氣品質 (US AQI)", null, Ui.text(this, c.aqi + "  " + aqi(c.aqi), 16, Ui.TEXT)));
            }
            if (!d.days.isEmpty() && d.days.get(0).sunrise > 0) {
                final WeatherData.Day t = d.days.get(0);
                now.addView(Rows.row(this, "日出／日落", null, Ui.text(this,
                        fmt("HH:mm", t.sunrise) + " / " + fmt("HH:mm", t.sunset), 16, Ui.TEXT)));
            }
        }
        if (!isSource) {
            now.addView(button(viewingAuto() ? "手環改用目前位置" : "手環改用這裡",
                    v -> {
                        if (viewingAuto()) {
                            setBandAuto();
                        } else {
                            setBandPlace(p);
                        }
                    }));
        }
        Ui.pressable(now, v -> {
            if (isSource) {
                w.refresh(true);
            } else {
                w.view(p, true);
            }
        });
        weather.addView(now, Ui.stacked(this));

        if (d == null) {
            if (!isSource && !w.viewing(p.key()) && w.viewError(p.key()).isEmpty()) {
                w.view(p, false);
            }
            return;
        }

        // Next 24 hours
        if (!d.hours.isEmpty()) {
            final LinearLayout hours = Ui.card(this);
            hours.addView(Ui.title(this, "接下來 24 小時"));
            final HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            final LinearLayout strip = new LinearLayout(this);
            strip.setOrientation(LinearLayout.HORIZONTAL);
            strip.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 4));
            for (final WeatherData.Hour h : d.hours) {
                final LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
                cell.addView(Ui.text(this, fmt("HH", h.time) + "時", 13, Ui.TEXT_DIM));
                final TextView t = Ui.text(this, h.temperature + "°", 20, Ui.TEXT);
                t.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
                cell.addView(t);
                cell.addView(Ui.text(this, WeatherCodes.label(h.wmoCode), 12, Ui.TEXT_DIM));
                strip.addView(cell);
            }
            hs.addView(strip);
            hours.addView(hs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            weather.addView(hours, Ui.stacked(this));
        }

        // Next days
        if (!d.days.isEmpty()) {
            final LinearLayout days = Ui.card(this);
            days.addView(Ui.title(this, "未來 " + d.days.size() + " 天"));
            int lo = Integer.MAX_VALUE;
            int hi = Integer.MIN_VALUE;
            for (final WeatherData.Day day : d.days) {
                lo = Math.min(lo, day.min);
                hi = Math.max(hi, day.max);
            }
            final long todayStart = d.fetchedAt;
            for (int i = 0; i < d.days.size(); i++) {
                final WeatherData.Day day = d.days.get(i);
                if (i > 0) {
                    days.addView(Rows.divider(this));
                }
                final String name = i == 0 ? "今天" : i == 1 ? "明天" : "週" + WEEK[weekday(todayStart, i)];
                final TextView right = Ui.text(this, day.min + "°  " + bar(day.min, day.max, lo, hi) + "  " + day.max + "°",
                        15, Ui.TEXT);
                right.setTypeface(android.graphics.Typeface.MONOSPACE);
                days.addView(Rows.row(this, name, WeatherCodes.label(day.wmoCode), right));
            }
            weather.addView(days, Ui.stacked(this));
        }

        final TextView note = Ui.text(this, "資料來源 Open-Meteo.com（CC BY 4.0）。點上面的卡片重新整理；"
                + "手環上的天氣連線時每 30 分鐘自動更新，自動定位會順便重新偵測縣市。", 13, Ui.TEXT_FAINT);
        note.setPadding(Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6), 0);
        weather.addView(note);
    }

    private void toast(final String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private static int weekday(final long baseUnix, final int plusDays) {
        final java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.setTimeInMillis(baseUnix * 1000);
        cal.add(java.util.Calendar.DAY_OF_MONTH, plusDays);
        return cal.get(java.util.Calendar.DAY_OF_WEEK) - 1;
    }

    /** A 10-cell text bar showing where [min, max] sits inside the week's range. */
    static String bar(final int min, final int max, final int lo, final int hi) {
        final int cells = 10;
        final float span = Math.max(1, hi - lo);
        final int a = Math.round((min - lo) / span * cells);
        final int b = Math.max(a + 1, Math.round((max - lo) / span * cells));
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cells; i++) {
            sb.append(i >= a && i < b ? '━' : '·');
        }
        return sb.toString();
    }

    private static String dir(final int deg) {
        return DIRS[Math.floorMod(Math.round(deg / 45f), 8)];
    }

    private static String uv(final double uv) {
        final String level = uv < 3 ? "低" : uv < 6 ? "中" : uv < 8 ? "高" : uv < 11 ? "很高" : "極高";
        return String.format(Locale.ROOT, "%.0f  %s", uv, level);
    }

    private static String aqi(final int a) {
        return a <= 50 ? "良好" : a <= 100 ? "普通" : a <= 150 ? "敏感族群不健康" : a <= 200 ? "不健康" : "非常不健康";
    }

    private static String fmt(final String pattern, final long unix) {
        return new SimpleDateFormat(pattern, Locale.ROOT).format(new Date(unix * 1000));
    }
}

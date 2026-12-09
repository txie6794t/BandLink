package tw.bandlink;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import tw.bandlink.features.HealthFeature;
import tw.bandlink.features.SettingsFeature;
import tw.bandlink.features.WatchfaceFeature;
import tw.bandlink.features.WeatherFeature;
import tw.bandlink.ui.ActivityTrackView;
import tw.bandlink.ui.BandIllustrationView;
import tw.bandlink.ui.DotMatrixView;
import tw.bandlink.ui.ThinBarView;
import tw.bandlink.ui.Ui;
import tw.bandlink.weather.WeatherCodes;
import tw.bandlink.weather.WeatherData;

/** One page, "我的裝置": band, today's health, weather, faces and shortcuts, in the dark card style. */
public class MainActivity extends BaseActivity {
    private static final int REQ_PERMS = 1;
    private static final int REQ_NOTIF = 2;

    private BluetoothAdapter adapter;
    private boolean resumed = false;

    // header
    private ImageView connButton;
    private View connDot;

    // device page
    private BandIllustrationView bandView;
    private ThinBarView batteryBar;
    private TextView batteryText;
    private TextView statusText;
    private DotMatrixView weatherTemp;
    private TextView weatherCity;
    private TextView weatherDesc;
    private TextView weatherFoot;
    private LinearLayout facesRow;
    private TextView facesSub;
    private final TextView[] aboutTileSub = new TextView[1];
    private final TextView[] notifyTileSub = new TextView[1];
    private final TextView[] findSub = new TextView[1];
    private TextView findTitle;
    private TextView nameView;
    private static final String DEFAULT_NAME = "Xiaomi Smart Band 11";

    // health page
    private ActivityTrackView tracks;
    private DotMatrixView calValue;
    private DotMatrixView stepValue;
    private DotMatrixView standValue;
    private DotMatrixView hrValue;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final BluetoothManager bm = getSystemService(BluetoothManager.class);
        adapter = bm != null ? bm.getAdapter() : null;
        buildUi();
        if (!band.prefs().hasBand()) {
            startActivity(new Intent(this, SettingsActivity.class));
        } else {
            askNotificationPermission();
        }
    }

    /** The foreground service needs its status notification to be visible (Android 13+). */
    private void askNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }
    }

    /** The band does not say when its face changes, so ask every minute while this page is open. */
    private final Runnable faceSync = new Runnable() {
        @Override
        public void run() {
            final WatchfaceFeature wf = app.watchfaces();
            if (band.isConnected() && (wf.installState() == WatchfaceFeature.InstallState.IDLE
                    || wf.installState() == WatchfaceFeature.InstallState.DONE
                    || wf.installState() == WatchfaceFeature.InstallState.FAILED)) {
                wf.refreshList();
            }
            facesHandler.postDelayed(this, 60_000);
        }
    };
    private final android.os.Handler facesHandler = new android.os.Handler(android.os.Looper.getMainLooper());

    /** Redraw the band picture at the start of every minute, like the band does. */
    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            renderBandPicture();
            facesHandler.postDelayed(this, 60_000 - (System.currentTimeMillis() % 60_000) + 50);
        }
    };

    /** Renaming the band in the phone's Bluetooth settings changes its alias. */
    private static final String ACTION_ALIAS_CHANGED = "android.bluetooth.action.ALIAS_CHANGED";
    private boolean nameReceiverOn = false;
    private final android.content.BroadcastReceiver nameReceiver = new android.content.BroadcastReceiver() {
        @Override
        public void onReceive(final android.content.Context context, final Intent intent) {
            renderName();
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        updateRealtime();
        renderName();
        facesHandler.removeCallbacks(clockTick);
        facesHandler.post(clockTick);
        if (!nameReceiverOn) {
            final android.content.IntentFilter f = new android.content.IntentFilter(ACTION_ALIAS_CHANGED);
            f.addAction(android.bluetooth.BluetoothDevice.ACTION_NAME_CHANGED);
            registerReceiver(nameReceiver, f, RECEIVER_EXPORTED);
            nameReceiverOn = true;
        }
        facesHandler.removeCallbacks(faceSync);
        facesHandler.post(faceSync);
        if (band.prefs().hasBand() && hasBtPermissions(false)) {
            tw.bandlink.service.BandService.start(this);
            if (!band.userDisconnected() && band.state() == BandManager.State.DISCONNECTED) {
                connect();
            }
        }
    }

    @Override
    protected void onPause() {
        resumed = false;
        facesHandler.removeCallbacks(faceSync);
        facesHandler.removeCallbacks(clockTick);
        if (nameReceiverOn) {
            unregisterReceiver(nameReceiver);
            nameReceiverOn = false;
        }
        updateRealtime();
        super.onPause();
    }

    // ------------------------------------------------------------------ layout

    private void buildUi() {
        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        // Tabs + round connection button
        final LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(this, 20), Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 10));
        header.addView(Ui.text(this, "我的裝置", 32, Ui.TEXT));
        header.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        final FrameLayout connWrap = new FrameLayout(this);
        connButton = new ImageView(this);
        connButton.setImageResource(R.drawable.ic_bluetooth);
        connButton.setBackground(Ui.circle(Ui.CARD));
        final int ip = Ui.dp(this, 15);
        connButton.setPadding(ip, ip, ip, ip);
        connWrap.addView(connButton, new FrameLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56)));
        connDot = new View(this);
        final FrameLayout.LayoutParams dotLp = new FrameLayout.LayoutParams(Ui.dp(this, 10), Ui.dp(this, 10));
        dotLp.gravity = Gravity.TOP | Gravity.END;
        dotLp.setMargins(0, Ui.dp(this, 2), Ui.dp(this, 2), 0);
        connWrap.addView(connDot, dotLp);
        Ui.pressable(connButton, v -> toggleConnection());
        header.addView(connWrap);
        root.addView(header);

        root.addView(page(buildDevicePage()), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentWithInsets(root);
    }

    private ScrollView page(final View content) {
        final ScrollView s = new ScrollView(this);
        s.setVerticalScrollBarEnabled(false);
        s.addView(content);
        return s;
    }

    private LinearLayout column() {
        final LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        final int p = Ui.dp(this, 14);
        col.setPadding(p, 0, p, Ui.dp(this, 32));
        return col;
    }

    private View buildDevicePage() {
        final LinearLayout col = column();

        bandView = new BandIllustrationView(this);
        Ui.pressable(bandView, v -> startActivity(new Intent(this, WatchfaceActivity.class)));
        col.addView(bandView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 330)));

        nameView = Ui.text(this, DEFAULT_NAME, 30, Ui.TEXT);
        nameView.setTypeface(Ui.serif());
        // One line on every screen width (narrow fold cover screens included): shrink instead of wrapping.
        nameView.setMaxLines(1);
        nameView.setAutoSizeTextTypeUniformWithConfiguration(16, 30, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        nameView.setGravity(Gravity.CENTER);
        nameView.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 18));
        col.addView(nameView, matchWrap());

        batteryBar = new ThinBarView(this);
        final LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 3));
        barLp.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(batteryBar, barLp);
        batteryText = Ui.text(this, "-- %", 16, Ui.TEXT);
        batteryText.setGravity(Gravity.CENTER);
        batteryText.setPadding(0, Ui.dp(this, 10), 0, 0);
        col.addView(batteryText, matchWrap());
        statusText = Ui.text(this, "", 13, Ui.TEXT_DIM);
        statusText.setGravity(Gravity.CENTER);
        statusText.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 22));
        col.addView(statusText, matchWrap());

        addHealthCards(col);
        col.addView(buildWeatherCard(), Ui.stacked(this));
        col.addView(buildFacesCard(), Ui.stacked(this));

        final LinearLayout find = Ui.tile(this, "找手環", "", R.drawable.ic_bell, findSub, v -> {
            final SettingsFeature s = app.settings();
            if (s.phoneRinging()) {
                s.stopPhoneRinging();
                return;
            }
            if (!band.isConnected()) {
                toast("手環沒有連線");
                return;
            }
            s.findBand(!s.findingBand());
        });
        findTitle = (TextView) find.getChildAt(0);
        final LinearLayout bandApps = Ui.tile(this, "App 管理", "", R.drawable.ic_apps, null,
                v -> startActivity(new Intent(this, BandAppsActivity.class)));
        final LinearLayout health = Ui.tile(this, "健康監測", "", R.drawable.ic_heart, null,
                v -> startActivity(new Intent(this, HealthSettingsActivity.class)));
        final LinearLayout profile = Ui.tile(this, "個人資料與目標", "", R.drawable.ic_steps, null,
                v -> startActivity(new Intent(this, ProfileActivity.class)));
        final LinearLayout notify = Ui.tile(this, "通知轉發", "", R.drawable.ic_bell, notifyTileSub,
                v -> startActivity(new Intent(this, NotificationSettingsActivity.class)));
        final LinearLayout about = Ui.tile(this, "關於", "", R.drawable.ic_info, aboutTileSub,
                v -> startActivity(new Intent(this, BandSettingsActivity.class)));
        col.addView(Ui.row(this, find, bandApps), Ui.stacked(this));
        col.addView(Ui.row(this, health, profile), Ui.stacked(this));
        col.addView(Ui.row(this, notify, about), Ui.stacked(this));
        return col;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout titleRow(final String title, final TextView right) {
        final LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.title(this, title), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(right);
        return top;
    }

    private View buildWeatherCard() {
        final LinearLayout card = Ui.card(this);
        weatherCity = Ui.text(this, "", 15, Ui.TEXT_DIM);
        card.addView(titleRow("天氣", weatherCity));

        final LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.HORIZONTAL);
        mid.setGravity(Gravity.BOTTOM);
        mid.setPadding(0, Ui.dp(this, 22), 0, Ui.dp(this, 12));
        weatherTemp = new DotMatrixView(this, 5.2f);
        mid.addView(weatherTemp);
        weatherDesc = Ui.text(this, "", 16, Ui.TEXT);
        weatherDesc.setPadding(Ui.dp(this, 16), 0, 0, 0);
        mid.addView(weatherDesc);
        card.addView(mid);

        weatherFoot = Ui.text(this, "", 13, Ui.TEXT_DIM);
        card.addView(weatherFoot);
        Ui.pressable(card, v -> startActivity(new Intent(this, WeatherActivity.class)));
        return card;
    }

    private View buildFacesCard() {
        final LinearLayout card = Ui.card(this);
        card.addView(titleRow("錶盤", Ui.text(this, "•••", 18, Ui.TEXT)));
        facesSub = Ui.subtitle(this, "");
        card.addView(facesSub);
        facesRow = new LinearLayout(this);
        facesRow.setOrientation(LinearLayout.HORIZONTAL);
        facesRow.setPadding(0, Ui.dp(this, 18), 0, 0);
        card.addView(facesRow);
        Ui.pressable(card, v -> startActivity(new Intent(this, WatchfaceActivity.class)));
        return card;
    }

    private void addHealthCards(final LinearLayout col) {

        // Today's activity, compact: tracks on the left, numbers on the right
        final LinearLayout today = Ui.card(this);
        today.addView(titleRow("今日活動", Ui.text(this, "即時", 13, Ui.TEXT_DIM)));
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        body.setGravity(Gravity.CENTER_VERTICAL);
        body.setPadding(0, Ui.dp(this, 12), 0, 0);
        tracks = new ActivityTrackView(this);
        final LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(Ui.dp(this, 112), Ui.dp(this, 76));
        tLp.setMargins(0, 0, Ui.dp(this, 16), 0);
        body.addView(tracks, tLp);
        final LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.VERTICAL);
        body.addView(stats, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        calValue = statRow(stats, Ui.ACCENT, "卡路里");
        stepValue = statRow(stats, Ui.TEXT, "步數");
        standValue = statRow(stats, 0xFF8A8A8A, "站立");
        hrValue = iconRow(stats, R.drawable.ic_heart, "心率");
        today.addView(body);
        col.addView(today, Ui.stacked(this));


    }

    private DotMatrixView statRow(final LinearLayout parent, final int dotColor, final String label) {
        final LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this, 3), 0, Ui.dp(this, 3));
        final View dot = new View(this);
        dot.setBackground(Ui.circle(dotColor));
        final LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(Ui.dp(this, 9), Ui.dp(this, 9));
        dLp.setMargins(Ui.dp(this, 2), 0, Ui.dp(this, 10), 0);
        row.addView(dot, dLp);
        row.addView(Ui.text(this, label, 14, Ui.TEXT_DIM), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final DotMatrixView value = new DotMatrixView(this, 1.7f);
        value.setAlignRight(true);
        row.addView(value);
        parent.addView(row);
        return value;
    }

    private DotMatrixView iconRow(final LinearLayout parent, final int icon, final String label) {
        final LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this, 3), 0, Ui.dp(this, 3));
        final ImageView iv = Ui.icon(this, icon, 13);
        final LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(Ui.dp(this, 13), Ui.dp(this, 13));
        iLp.setMargins(0, 0, Ui.dp(this, 8), 0);
        row.addView(iv, iLp);
        row.addView(Ui.text(this, label, 14, Ui.TEXT_DIM), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final DotMatrixView value = new DotMatrixView(this, 1.7f);
        value.setAlignRight(true);
        row.addView(value);
        parent.addView(row);
        return value;
    }

    // ------------------------------------------------------------------ behaviour

    /** Live stats keep the band's sensor busy: only while this page is on screen. */
    private void updateRealtime() {
        app.health().setRealtime(resumed);
    }

    private void toggleConnection() {
        if (band.state() == BandManager.State.DISCONNECTED) {
            connect();
        } else {
            band.disconnect();
        }
    }

    private void connect() {
        if (!band.prefs().hasBand()) {
            startActivity(new Intent(this, SettingsActivity.class));
            return;
        }
        if (!hasBtPermissions(true)) {
            return;
        }
        final String err = band.connect(adapter);
        if (err != null) {
            toast(err);
        }
    }

    private boolean hasBtPermissions(final boolean ask) {
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED) {
            return true;
        }
        if (ask) {
            requestPermissions(new String[]{
                    Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN}, REQ_PERMS);
        }
        return false;
    }

    @Override
    public void onRequestPermissionsResult(final int requestCode, final String[] permissions, final int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ_PERMS && hasBtPermissions(false)) {
            connect();
        }
    }

    private void toast(final String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------ render

    @Override
    public void onBandChanged() {
        if (bandView == null) {
            return;
        }
        final boolean connected = band.isConnected();
        final boolean connecting = band.state() == BandManager.State.CONNECTING;
        connButton.setImageTintList(ColorStateList.valueOf(connected ? Ui.TEXT : Ui.TEXT_FAINT));
        connDot.setVisibility(connected || connecting ? View.VISIBLE : View.GONE);
        connDot.setBackground(Ui.circle(connecting ? 0xFFFFB020 : Ui.GOOD));

        final int level = band.battery();
        bandView.setBattery(level, connected);
        batteryBar.setFraction(connected && level >= 0 ? level / 100f : 0f);
        batteryBar.setFillColor(level >= 0 && level <= 20 ? Ui.ACCENT : Ui.TEXT);
        batteryText.setText(connected && level >= 0 ? level + " %" + (band.charging() ? "  充電中" : "") : "-- %");
        statusText.setText(connected ? "已連線" : band.status());

        renderWeather();
        renderFaces();

        aboutTileSub[0].setText("BandLink " + BuildConfig.VERSION_NAME);
        renderFind();

        notifyTileSub[0].setText(!tw.bandlink.notify.NotifyPrefs.hasAccess(this) ? "尚未允許通知存取"
                : !band.prefs().getBool(tw.bandlink.notify.NotifyPrefs.ENABLED, true) ? "已關閉"
                : "已開啟・本次轉發 " + app.notifications().forwardedCount() + " 則");

        renderHealth();
    }

    private void renderWeather() {
        final WeatherFeature w = app.weather();
        final WeatherData d = w.latest();
        weatherCity.setText(w.hasSource() ? w.sourceName() : "未設定地點");
        if (d == null) {
            weatherTemp.setText("--°");
            weatherDesc.setText(w.updating() ? "更新中…" : "");
            weatherFoot.setText(!w.error().isEmpty() ? w.error()
                    : w.hasSource() ? "點一下看天氣" : "點一下設定地點");
            return;
        }
        weatherTemp.setText(d.current.temperature + "°");
        String range = "";
        if (!d.days.isEmpty()) {
            range = "   " + d.days.get(0).min + "° / " + d.days.get(0).max + "°";
        }
        weatherDesc.setText(WeatherCodes.label(d.current.wmoCode) + range);
        String foot = "更新於 " + new SimpleDateFormat("HH:mm", Locale.ROOT).format(new Date(d.fetchedAt * 1000));
        if (w.pushedAt() > 0) {
            foot += "・已送到手環";
        }
        if (w.updating()) {
            foot = "更新中…";
        } else if (!w.error().isEmpty()) {
            foot = w.error();
        }
        weatherFoot.setText(foot);
    }

    private void renderFind() {
        final SettingsFeature s = app.settings();
        if (s.phoneRinging()) {
            findTitle.setText("手環在找手機");
            findSub[0].setText("手機響鈴中，點一下停止");
        } else if (s.findingBand()) {
            findTitle.setText("找手環");
            findSub[0].setText("手環震動中，點一下停止");
        } else {
            findTitle.setText("找手環");
            findSub[0].setText(band.isConnected() ? "讓手環震動" : "手環沒有連線");
        }
    }

    private void renderFaces() {
        final WatchfaceFeature wf = app.watchfaces();
        facesRow.removeAllViews();
        if (!wf.listLoaded()) {
            facesSub.setText(band.isConnected() ? "讀取中…" : "連線後顯示手環上的錶盤");
            return;
        }
        final WatchfaceFeature.Face active = wf.activeFace();
        renderBandPicture();
        facesSub.setText(wf.faces().size() + " 個錶盤" + (active != null ? "・使用中：" + active.name : ""));
        int shown = 0;
        for (final WatchfaceFeature.Face f : wf.faces()) {
            if (shown == 3) {
                break;
            }
            facesRow.addView(faceChip(this, f), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            shown++;
        }
        while (shown++ < 3) {
            facesRow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        }
    }

    /**
     * The band picture shows the band's face: drawn live from its .bin with the current time, weather and
     * stats when it is one of the bundled faces, the stored preview for retired BandLink faces, or a drawn
     * clock plus the name for Xiaomi's.
     */
    private void renderBandPicture() {
        if (bandView == null) {
            return;
        }
        final WatchfaceFeature wf = app.watchfaces();
        final WatchfaceFeature.Face active = wf.listLoaded() ? wf.activeFace() : null;
        if (active == null) {
            liveId = null;
            bandView.setFace(null, null);
            return;
        }
        final tw.bandlink.ui.FaceRenderer r = app.builtinFaces().renderer(active.id);
        if (r != null) {
            // Live stats arrive every few seconds: only redraw when something on the face can change.
            final java.util.Map<String, Integer> values = tw.bandlink.features.FaceValues.now(app);
            if (!active.id.equals(liveId) || !values.equals(liveValues)) {
                liveId = active.id;
                liveValues = values;
                bandView.setFace(r.render(values), null);
            }
            return;
        }
        liveId = null;
        final android.graphics.Bitmap pic = app.builtinFaces().preview(active.id);
        bandView.setFace(pic, pic == null ? active.name : null);
    }

    private String liveId;
    private java.util.Map<String, Integer> liveValues;

    /** The band's name as set in the phone's Bluetooth settings (its alias), else the model name. */
    private void renderName() {
        if (nameView == null) {
            return;
        }
        String name = null;
        final String mac = band.prefs().mac();
        if (adapter != null && !mac.isEmpty()
                && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
            try {
                final android.bluetooth.BluetoothDevice d = adapter.getRemoteDevice(mac);
                name = d.getAlias();
                if (name == null || name.trim().isEmpty()) {
                    name = d.getName();
                }
            } catch (final IllegalArgumentException | SecurityException e) {
                name = null;
            }
        }
        nameView.setText(name == null || name.trim().isEmpty() ? DEFAULT_NAME : name.trim());
    }

    /** The face's preview (when it is one of ours) in a pill outline, name under it. */
    static View faceChip(final android.content.Context c, final WatchfaceFeature.Face f) {
        return WatchfaceActivity.thumbView(c, f.name, BandApp.of(c).builtinFaces().preview(f.id), f.active, null, null);
    }

    private void renderHealth() {
        final HealthFeature h = app.health();
        final int goalCal = band.prefs().getInt(BandPrefs.GOAL_CALORIES);
        final int goalSteps = band.prefs().getInt(BandPrefs.GOAL_STEPS);
        final int goalStand = band.prefs().getInt(BandPrefs.GOAL_STANDING);
        final int cal = h.calories();
        final int steps = h.steps();
        final int stand = h.standingHours();
        tracks.setFractions(cal < 0 ? 0 : cal / (float) goalCal,
                steps < 0 ? 0 : steps / (float) goalSteps,
                stand < 0 ? 0 : stand / (float) goalStand);
        calValue.setText((cal < 0 ? "-" : String.valueOf(cal)) + "/" + goalCal);
        stepValue.setText((steps < 0 ? "-" : String.valueOf(steps)) + "/" + goalSteps);
        standValue.setText((stand < 0 ? "-" : String.valueOf(stand)) + "/" + goalStand);
        hrValue.setText(h.heartRate() < 0 ? "--" : String.valueOf(h.heartRate()));

    }

    static String shortDate(final long unixSeconds) {
        return new SimpleDateFormat("MM-dd", Locale.ROOT).format(new Date(unixSeconds * 1000));
    }
}

package tw.bandlink;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import tw.bandlink.ui.Ui;
import tw.bandlink.xiaomi.Hex;

/** Band MAC + auth key, and a shortcut to the weather places. */
public class SettingsActivity extends BaseActivity {
    private static final String BAND_NAME_PREFIX = "Xiaomi Smart Band";
    private static final int REQ_PERMS = 2;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService net = Executors.newSingleThreadExecutor();

    private BluetoothAdapter adapter;
    private EditText macField;
    private EditText keyField;
    private TextView bandStatus;
    private TextView cityStatus;
    private boolean discoveryRegistered = false;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final BluetoothManager bm = getSystemService(BluetoothManager.class);
        adapter = bm != null ? bm.getAdapter() : null;

        final LinearLayout col = buildSubpage("裝置設定");

        // ---- band
        final LinearLayout bandCard = Ui.card(this);
        bandCard.addView(Ui.title(this, "手環"));
        macField = field("MAC，例如 AA:BB:CC:DD:EE:FF",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        macField.setText(band.prefs().mac());
        bandCard.addView(macField, fieldLp());
        keyField = field("Auth key（32 位 hex）",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyField.setText(band.prefs().authKey());
        bandCard.addView(keyField, fieldLp());
        bandStatus = Ui.text(this, "", 13, Ui.TEXT_DIM);
        bandStatus.setPadding(0, Ui.dp(this, 10), 0, 0);
        bandCard.addView(bandStatus);

        final LinearLayout bandButtons = new LinearLayout(this);
        bandButtons.setOrientation(LinearLayout.HORIZONTAL);
        bandButtons.setPadding(0, Ui.dp(this, 16), 0, 0);
        bandButtons.addView(Ui.pillButton(this, "找手環", false, v -> findBand()));
        final View gap = new View(this);
        bandButtons.addView(gap, new LinearLayout.LayoutParams(Ui.dp(this, 10), 1));
        bandButtons.addView(Ui.pillButton(this, "儲存", true, v -> saveBand()));
        bandCard.addView(bandButtons);
        col.addView(bandCard, Ui.stacked(this));

        // ---- weather place (managed on the weather page)
        final LinearLayout cityCard = Ui.card(this);
        cityCard.addView(Ui.title(this, "天氣地點"));
        cityStatus = Ui.subtitle(this, "");
        cityCard.addView(cityStatus);
        cityCard.addView(credit());
        Ui.pressable(cityCard, v -> startActivity(new Intent(this, WeatherActivity.class)));
        col.addView(cityCard, Ui.stacked(this));

        renderCity();
    }

    @Override
    protected void onDestroy() {
        stopDiscovery();
        net.shutdownNow();
        super.onDestroy();
    }

    private EditText field(final String hint, final int inputType) {
        final EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(Ui.TEXT_FAINT);
        e.setTextColor(Ui.TEXT);
        e.setTextSize(16);
        e.setSingleLine(true);
        e.setInputType(inputType);
        e.setBackground(Ui.rounded(Ui.CARD_RAISED, Ui.dp(this, 16)));
        final int ph = Ui.dp(this, 16);
        final int pv = Ui.dp(this, 14);
        e.setPadding(ph, pv, ph, pv);
        return e;
    }

    private LinearLayout.LayoutParams fieldLp() {
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(this, 14), 0, 0);
        return lp;
    }

    private TextView credit() {
        final TextView t = Ui.text(this, "天氣資料：Open-Meteo.com（CC BY 4.0）", 12, Ui.TEXT_FAINT);
        t.setPadding(0, Ui.dp(this, 14), 0, 0);
        return t;
    }

    private void toast(final String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------ band

    private void saveBand() {
        final String mac = macField.getText().toString().trim().toUpperCase(java.util.Locale.ROOT);
        String key = keyField.getText().toString().trim();
        if (key.startsWith("0x") || key.startsWith("0X")) {
            key = key.substring(2);
        }
        if (!BluetoothAdapter.checkBluetoothAddress(mac)) {
            bandStatus.setText("MAC 格式不對，要像 AA:BB:CC:DD:EE:FF");
            return;
        }
        try {
            if (Hex.parse(key).length != 16) {
                bandStatus.setText("Auth key 要 32 位 hex");
                return;
            }
        } catch (final IllegalArgumentException e) {
            bandStatus.setText("Auth key 不是合法的 hex");
            return;
        }
        band.prefs().setBand(mac, key);
        bandStatus.setText("已儲存");
        toast("已儲存，回主畫面按藍牙鈕連線");
    }

    @SuppressLint("MissingPermission")
    private void findBand() {
        if (adapter == null) {
            bandStatus.setText("這支手機沒有藍牙");
            return;
        }
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{
                    Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN}, REQ_PERMS);
            return;
        }
        if (!adapter.isEnabled()) {
            bandStatus.setText("請先打開藍牙");
            return;
        }
        for (final BluetoothDevice d : adapter.getBondedDevices()) {
            final String name = d.getName();
            if (name != null && name.startsWith(BAND_NAME_PREFIX)) {
                macField.setText(d.getAddress());
                bandStatus.setText("已配對的裝置中找到：" + name);
                return;
            }
        }
        bandStatus.setText("已配對清單裡沒有手環，掃描中（約 12 秒）…");
        if (!discoveryRegistered) {
            final IntentFilter f = new IntentFilter(BluetoothDevice.ACTION_FOUND);
            f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
            registerReceiver(discoveryReceiver, f);
            discoveryRegistered = true;
        }
        adapter.startDiscovery();
    }

    @Override
    public void onRequestPermissionsResult(final int requestCode, final String[] permissions, final int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ_PERMS
                && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
            findBand();
        }
    }

    private final BroadcastReceiver discoveryReceiver = new BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        @Override
        public void onReceive(final Context context, final Intent intent) {
            if (BluetoothDevice.ACTION_FOUND.equals(intent.getAction())) {
                @SuppressWarnings("deprecation") // typed overload needs API 33, minSdk is 31
                final BluetoothDevice d = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (d == null) {
                    return;
                }
                final String name = d.getName();
                if (name != null && name.startsWith(BAND_NAME_PREFIX)) {
                    macField.setText(d.getAddress());
                    bandStatus.setText("掃描找到：" + name);
                    stopDiscovery();
                }
            } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(intent.getAction())) {
                if (macField.getText().length() == 0) {
                    bandStatus.setText("沒找到手環，請手動輸入 MAC");
                }
                stopDiscovery();
            }
        }
    };

    @SuppressLint("MissingPermission")
    private void stopDiscovery() {
        if (adapter != null
                && checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED) {
            adapter.cancelDiscovery();
        }
        if (discoveryRegistered) {
            unregisterReceiver(discoveryReceiver);
            discoveryRegistered = false;
        }
    }

    // ------------------------------------------------------------------ city

    @Override
    protected void onResume() {
        super.onResume();
        renderCity();
    }

    private void renderCity() {
        final tw.bandlink.features.WeatherFeature w = app.weather();
        cityStatus.setText(w.hasSource() ? "手環目前用：" + w.sourceName() : "還沒設定");
    }
}

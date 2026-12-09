package tw.bandlink;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.text.format.DateFormat;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArraySet;

import tw.bandlink.proto.xiaomi.XiaomiProto;
import tw.bandlink.proto.xiaomi.XiaomiSystem;
import tw.bandlink.xiaomi.BandConnection;
import tw.bandlink.xiaomi.ClockSync;
import tw.bandlink.xiaomi.Hex;
import tw.bandlink.xiaomi.SystemCommands;

/**
 * The one connection to the band, shared by every screen. Holds the decoded band state and
 * routes commands to feature modules. Everything here runs on the main thread.
 */
public final class BandManager implements BandConnection.Listener {
    public enum State { DISCONNECTED, CONNECTING, CONNECTED }

    /** Notified on the main thread whenever any band state changes. */
    public interface Observer {
        void onBandChanged();
    }

    /** A module that owns one command type (weather, watchfaces, health...). Main thread. */
    public interface Feature {
        /** True for the Command.type values this feature decodes. */
        boolean handles(int commandType);

        void onConnected();

        void onCommand(XiaomiProto.Command cmd);

        default void onActivityData(final byte[] chunk) {
        }

        default void onDataProgress(final int acked, final int total) {
        }

        void onDisconnected();
    }

    private static final int MAX_LOG_BYTES = 10 * 1024;  // keep only the newest ~10 KB

    private final Context context;
    private final BandPrefs prefs;
    private final List<Feature> features = new ArrayList<>();
    private final CopyOnWriteArraySet<Observer> observers = new CopyOnWriteArraySet<>();
    private final ArrayDeque<String> log = new ArrayDeque<>();
    private int logBytes = 0;

    private BandConnection connection;
    private State state = State.DISCONNECTED;
    private String status = "尚未連線";
    private boolean userDisconnected = false;
    private int battery = -1;
    private boolean charging = false;
    private String model = "";
    private String firmware = "";
    private String lastClockSync = "";

    public BandManager(final Context context) {
        this.context = context.getApplicationContext();
        this.prefs = new BandPrefs(context);
        log("BandLink " + BuildConfig.VERSION_NAME + " 啟動");
    }

    // ------------------------------------------------------------------ public API

    public BandPrefs prefs() {
        return prefs;
    }

    public Context context() {
        return context;
    }

    public void addFeature(final Feature feature) {
        features.add(feature);
    }

    public void addObserver(final Observer o) {
        observers.add(o);
    }

    public void removeObserver(final Observer o) {
        observers.remove(o);
    }

    public State state() {
        return state;
    }

    public boolean isConnected() {
        return state == State.CONNECTED;
    }

    public String status() {
        return status;
    }

    public int battery() {
        return battery;
    }

    public boolean charging() {
        return charging;
    }

    public String model() {
        return model;
    }

    public String firmware() {
        return firmware;
    }

    public String lastClockSync() {
        return lastClockSync;
    }

    /** True when the user pressed disconnect; auto-connect leaves the band alone until then. */
    public boolean userDisconnected() {
        return userDisconnected;
    }

    /**
     * Connect with the saved MAC and key. Caller must hold BLUETOOTH_CONNECT.
     *
     * @return null when connecting started, otherwise a message for the user
     */
    @SuppressLint("MissingPermission")
    public String connect(final BluetoothAdapter adapter) {
        if (state != State.DISCONNECTED) {
            return null;
        }
        if (adapter == null) {
            return "這支手機沒有藍牙";
        }
        if (!adapter.isEnabled()) {
            return "請先打開藍牙";
        }
        final String mac = prefs.mac();
        if (!BluetoothAdapter.checkBluetoothAddress(mac)) {
            return "請先到「裝置設定」填手環 MAC";
        }
        final byte[] key;
        try {
            key = Hex.parse(prefs.authKey());
        } catch (final IllegalArgumentException e) {
            return "Auth key 不是合法的 hex";
        }
        if (key.length != 16) {
            return "Auth key 要 32 位 hex";
        }
        userDisconnected = false;
        state = State.CONNECTING;
        status = "連線中…";
        connection = new BandConnection(key, this);
        connection.connect(adapter, adapter.getRemoteDevice(mac));
        notifyObservers();
        return null;
    }

    public void disconnect() {
        userDisconnected = true;
        if (connection != null) {
            connection.disconnect();
        }
    }

    public void send(final XiaomiProto.Command cmd) {
        if (connection != null && isConnected()) {
            connection.send(cmd);
        }
    }

    public void sendDataChunks(final List<byte[]> chunks) {
        if (connection != null && isConnected()) {
            connection.sendDataChunks(chunks);
        }
    }

    public void requestBattery() {
        send(SystemCommands.requestBattery());
    }

    public void syncTime() {
        if (!isConnected()) {
            return;
        }
        final boolean is24Hour = DateFormat.is24HourFormat(context);
        final Calendar now = Calendar.getInstance();
        send(ClockSync.buildSetTime(now, is24Hour));
        lastClockSync = String.format(Locale.ROOT, "%1$tH:%1$tM:%1$tS", now);
        log(String.format(Locale.ROOT, "對時：%1$tF %1$tT %2$s（%3$s）",
                now, now.getTimeZone().getID(), is24Hour ? "24 小時制" : "12 小時制"));
        notifyObservers();
    }

    public String logText() {
        final StringBuilder sb = new StringBuilder();
        for (final String line : log) {
            sb.append(line).append('\n');
        }
        return sb.toString();
    }

    private static int bytes(final String s) {
        return s.getBytes(java.nio.charset.StandardCharsets.UTF_8).length + 1;
    }

    public void log(final String line) {
        final String ts = new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date());
        final String entry = ts + " " + line;
        log.addLast(entry);
        logBytes += bytes(entry);
        while (logBytes > MAX_LOG_BYTES && log.size() > 1) {
            logBytes -= bytes(log.removeFirst());
        }
    }

    public void notifyObservers() {
        for (final Observer o : observers) {
            o.onBandChanged();
        }
    }

    // ------------------------------------------------------------------ BandConnection.Listener

    @Override
    public void onStatus(final String s) {
        status = s;
        log(s);
        notifyObservers();
    }

    @Override
    public void onLog(final String line) {
        log(line);
    }

    @Override
    public void onAuthenticated() {
        state = State.CONNECTED;
        status = "已連線";
        notifyObservers();
        syncTime();
        send(SystemCommands.requestDeviceInfo());
        requestBattery();
        for (final Feature f : features) {
            try {
                f.onConnected();
            } catch (final RuntimeException e) {
                log("功能初始化錯誤：" + e);
            }
        }
    }

    @Override
    public void onCommand(final XiaomiProto.Command cmd) {
        if (cmd.getType() == SystemCommands.TYPE) {
            onSystemCommand(cmd);
        }
        // Every feature that owns the type sees the command; each ignores subtypes it does not know.
        boolean any = false;
        for (final Feature f : features) {
            if (f.handles(cmd.getType())) {
                any = true;
                try {
                    f.onCommand(cmd);
                } catch (final RuntimeException e) {
                    log("處理指令 " + cmd.getType() + "/" + cmd.getSubtype() + " 時錯誤：" + e);
                }
            }
        }
        if (any) {
            notifyObservers();
        } else if (cmd.getType() != SystemCommands.TYPE) {
            // Nobody owns this type: log it so unknown band traffic (e.g. band app messages) shows up.
            final byte[] raw = cmd.toByteArray();
            log("未處理指令 " + cmd.getType() + "/" + cmd.getSubtype() + "（" + raw.length + " bytes）："
                    + Hex.toHex(raw.length > 200 ? java.util.Arrays.copyOf(raw, 200) : raw));
        }
    }

    @Override
    public void onActivityData(final byte[] chunk) {
        for (final Feature f : features) {
            f.onActivityData(chunk);
        }
    }

    @Override
    public void onDataProgress(final int acked, final int total) {
        for (final Feature f : features) {
            f.onDataProgress(acked, total);
        }
        notifyObservers();
    }

    @Override
    public void onDisconnected(final String reason) {
        state = State.DISCONNECTED;
        status = "已中斷：" + reason;
        log(status);
        connection = null;
        for (final Feature f : features) {
            f.onDisconnected();
        }
        notifyObservers();
    }

    private void onSystemCommand(final XiaomiProto.Command cmd) {
        if (!cmd.hasSystem()) {
            return;
        }
        switch (cmd.getSubtype()) {
            case SystemCommands.CMD_BATTERY:
                if (cmd.getSystem().hasPower() && cmd.getSystem().getPower().hasBattery()) {
                    final XiaomiSystem.Battery b = cmd.getSystem().getPower().getBattery();
                    battery = b.getLevel();
                    charging = b.hasState() && b.getState() == SystemCommands.CHARGE_STATE_CHARGING;
                    log("電量 " + battery + "%" + (charging ? "（充電中）" : ""));
                }
                break;
            case SystemCommands.CMD_DEVICE_INFO:
                if (cmd.getSystem().hasDeviceInfo()) {
                    model = cmd.getSystem().getDeviceInfo().getModel();
                    firmware = cmd.getSystem().getDeviceInfo().getFirmware();
                    log("裝置資訊：model=" + model + " fw=" + firmware);
                }
                break;
            default:
                break;
        }
        notifyObservers();
    }
}

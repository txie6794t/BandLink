package tw.bandlink.service;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import tw.bandlink.BandApp;
import tw.bandlink.BandManager;
import tw.bandlink.MainActivity;
import tw.bandlink.R;

/**
 * Keeps BandLink alive in the background (foreground service, type connectedDevice) so the band
 * stays connected: reconnects with back-off 10 s, 30 s, 1 min, 5 min after a drop, re-syncs
 * workouts every hour, and shows connection and battery in an ongoing notification.
 */
public class BandService extends Service implements BandManager.Observer {
    private static final String CHANNEL = "band";
    private static final int NOTIF_ID = 1;
    private static final long[] BACKOFF_MS = {10_000, 30_000, 60_000, 300_000};

    private final Handler main = new Handler(Looper.getMainLooper());
    private BandManager band;
    private int attempt = 0;
    private BandManager.State lastState;
    private String lastText = "";
    private PowerManager.WakeLock connectLock;

    private final Runnable reconnect = this::tryConnect;

    private final BroadcastReceiver btReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(final Context c, final Intent i) {
            if (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) == BluetoothAdapter.STATE_ON) {
                attempt = 0;
                main.removeCallbacks(reconnect);
                main.postDelayed(reconnect, 3_000);
            }
        }
    };

    /** Start (or keep) the service. Safe to call from an activity in the foreground or from boot. */
    public static void start(final Context c) {
        try {
            c.startForegroundService(new Intent(c, BandService.class));
        } catch (final RuntimeException e) {
            // not allowed from the background right now; the next app start will try again
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        band = BandApp.of(this).band();
        final NotificationManager nm = getSystemService(NotificationManager.class);
        final NotificationChannel ch = new NotificationChannel(CHANNEL, "手環連線", NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
        startForeground(NOTIF_ID, build("BandLink 背景執行中"), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        band.addObserver(this);
        registerReceiver(btReceiver, new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED));
        lastState = band.state();
        band.log("背景服務啟動");
    }

    @Override
    public int onStartCommand(final Intent intent, final int flags, final int startId) {
        if (band.state() == BandManager.State.DISCONNECTED) {
            tryConnect();
        }
        update();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        band.removeObserver(this);
        unregisterReceiver(btReceiver);
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(final Intent intent) {
        return null;
    }

    private void tryConnect() {
        if (band.state() != BandManager.State.DISCONNECTED || band.userDisconnected() || !band.prefs().hasBand()) {
            return;
        }
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        final BluetoothManager bm = getSystemService(BluetoothManager.class);
        final BluetoothAdapter adapter = bm != null ? bm.getAdapter() : null;
        if (adapter == null || !adapter.isEnabled()) {
            return; // the Bluetooth-on broadcast will bring us back
        }
        holdCpuWhileConnecting();
        final String err = band.connect(adapter);
        if (err != null) {
            band.log("自動重連：" + err);
        }
    }

    private void holdCpuWhileConnecting() {
        final PowerManager pm = getSystemService(PowerManager.class);
        if (pm == null) {
            return;
        }
        if (connectLock == null) {
            connectLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BandLink:connect");
            connectLock.setReferenceCounted(false);
        }
        connectLock.acquire(30_000);
    }

    @Override
    public void onBandChanged() {
        final BandManager.State s = band.state();
        if (s != lastState) {
            if (s == BandManager.State.CONNECTED) {
                attempt = 0;
                main.removeCallbacks(reconnect);
                if (connectLock != null && connectLock.isHeld()) {
                    connectLock.release();
                }
            } else if (s == BandManager.State.DISCONNECTED && !band.userDisconnected()) {
                final long delay = BACKOFF_MS[Math.min(attempt, BACKOFF_MS.length - 1)];
                attempt++;
                main.removeCallbacks(reconnect);
                main.postDelayed(reconnect, delay);
                band.log("將在 " + delay / 1000 + " 秒後自動重連（第 " + attempt + " 次）");
            }
            lastState = s;
        }
        update();
    }

    private void update() {
        final String text;
        if (band.isConnected()) {
            text = "已連線" + (band.battery() >= 0 ? "・手環電量 " + band.battery() + "%" : "");
        } else if (band.state() == BandManager.State.CONNECTING) {
            text = "連線中…";
        } else if (band.userDisconnected()) {
            text = "已手動中斷";
        } else {
            text = "未連線，會自動重連";
        }
        if (!text.equals(lastText)) {
            lastText = text;
            getSystemService(NotificationManager.class).notify(NOTIF_ID, build(text));
        }
    }

    private Notification build(final String text) {
        final PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_bluetooth)
                .setContentTitle("BandLink")
                .setContentText(text)
                .setOngoing(true)
                .setContentIntent(open)
                .build();
    }
}

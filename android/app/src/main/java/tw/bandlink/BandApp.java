package tw.bandlink;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;

import tw.bandlink.features.BuiltinFaces;
import tw.bandlink.features.HealthFeature;
import tw.bandlink.features.NotificationFeature;
import tw.bandlink.features.SettingsFeature;
import tw.bandlink.features.WatchfaceFeature;
import tw.bandlink.features.WearAppFeature;
import tw.bandlink.features.WeatherFeature;

/** Owns the single {@link BandManager} so the connection survives screen changes. */
public class BandApp extends Application {
    private BandManager band;
    private WeatherFeature weather;
    private HealthFeature health;
    private WatchfaceFeature watchfaces;
    private BuiltinFaces builtinFaces;
    private SettingsFeature settings;
    private NotificationFeature notifications;
    private WearAppFeature wearApps;

    @Override
    public void onCreate() {
        super.onCreate();
        band = new BandManager(this);
        weather = new WeatherFeature(band);
        health = new HealthFeature(band);
        watchfaces = new WatchfaceFeature(band);
        band.addFeature(weather);
        band.addFeature(health);
        band.addFeature(watchfaces);
        settings = new SettingsFeature(band);
        band.addFeature(settings);
        notifications = new NotificationFeature(band);
        band.addFeature(notifications);
        wearApps = new WearAppFeature(band);
        band.addFeature(wearApps);
        builtinFaces = new BuiltinFaces(this);

        // Keep the band's clock right when the phone's time or zone changes.
        final IntentFilter f = new IntentFilter(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(final Context context, final Intent intent) {
                if (band.isConnected()) {
                    band.log("手機時間/時區變了，重新對時");
                    band.syncTime();
                }
            }
        }, f);
    }

    public static BandApp of(final Context c) {
        return (BandApp) c.getApplicationContext();
    }

    public BandManager band() {
        return band;
    }

    public WearAppFeature wearApps() {
        return wearApps;
    }

    public WeatherFeature weather() {
        return weather;
    }

    public HealthFeature health() {
        return health;
    }

    public WatchfaceFeature watchfaces() {
        return watchfaces;
    }

    public BuiltinFaces builtinFaces() {
        return builtinFaces;
    }

    public SettingsFeature settings() {
        return settings;
    }

    public NotificationFeature notifications() {
        return notifications;
    }
}

package tw.bandlink.weather;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Finds the phone's city for the weather: a coarse (network) location fix, reverse-geocoded by the
 * phone's own Geocoder to a county/city name. Blocking: call off the main thread.
 * Coordinates are rounded to 0.01 degrees (about 1 km) before they go anywhere.
 */
public final class Locator {
    private static final long FIX_TIMEOUT_MS = 20_000;
    private static final long LAST_KNOWN_MAX_AGE_MS = 6 * 60 * 60 * 1000L;
    private static final java.util.concurrent.Executor CALLBACKS = Executors.newSingleThreadExecutor();

    private Locator() {
    }

    public static boolean hasPermission(final Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean hasBackgroundPermission(final Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** Current city; throws with a short Chinese message when location is off or unavailable. */
    public static SavedPlace locate(final Context context) throws IOException {
        if (!hasPermission(context)) {
            throw new IOException("沒有定位權限");
        }
        final LocationManager lm = context.getSystemService(LocationManager.class);
        if (lm == null || !lm.isLocationEnabled()) {
            throw new IOException("手機定位是關閉的");
        }
        Location fix = currentFix(lm);
        if (fix == null) {
            fix = lastKnown(lm);
        }
        if (fix == null) {
            throw new IOException("暫時定不到位置");
        }
        final double lat = Math.round(fix.getLatitude() * 100) / 100.0;
        final double lon = Math.round(fix.getLongitude() * 100) / 100.0;
        String name = "";
        try {
            name = cityOf(context, lat, lon);
        } catch (final IOException ignored) {
            // keep the weather even if the name lookup fails
        }
        return new SavedPlace(name.isEmpty() ? "目前位置" : name, lat, lon);
    }

    @SuppressLint("MissingPermission")
    private static Location currentFix(final LocationManager lm) {
        final String provider;
        if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
            provider = LocationManager.NETWORK_PROVIDER;
        } else if (lm.hasProvider(LocationManager.FUSED_PROVIDER) && lm.isProviderEnabled(LocationManager.FUSED_PROVIDER)) {
            provider = LocationManager.FUSED_PROVIDER;
        } else if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            provider = LocationManager.GPS_PROVIDER;
        } else {
            return null;
        }
        final CountDownLatch done = new CountDownLatch(1);
        final AtomicReference<Location> out = new AtomicReference<>();
        final android.os.CancellationSignal cancel = new android.os.CancellationSignal();
        try {
            lm.getCurrentLocation(provider, cancel, CALLBACKS, loc -> {
                out.set(loc);
                done.countDown();
            });
            if (!done.await(FIX_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                cancel.cancel();
            }
        } catch (final InterruptedException e) {
            cancel.cancel();
            Thread.currentThread().interrupt();
        } catch (final SecurityException | IllegalArgumentException e) {
            return null;
        }
        return out.get();
    }

    @SuppressLint("MissingPermission")
    private static Location lastKnown(final LocationManager lm) {
        Location best = null;
        for (final String p : lm.getProviders(true)) {
            try {
                final Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) {
                    best = l;
                }
            } catch (final SecurityException ignored) {
                // provider needs a permission we do not have
            }
        }
        if (best != null && System.currentTimeMillis() - best.getTime() > LAST_KNOWN_MAX_AGE_MS) {
            return null;
        }
        return best;
    }

    @SuppressWarnings("deprecation")  // the async variant needs API 33; this runs off the main thread anyway
    private static String cityOf(final Context context, final double lat, final double lon) throws IOException {
        if (!Geocoder.isPresent()) {
            return "";
        }
        final Geocoder g = new Geocoder(context, Locale.TRADITIONAL_CHINESE);
        final List<Address> list = g.getFromLocation(lat, lon, 1);
        if (list == null || list.isEmpty()) {
            return "";
        }
        final Address a = list.get(0);
        return CityName.pick(a.getCountryCode(), a.getAdminArea(), a.getSubAdminArea(), a.getLocality());
    }
}

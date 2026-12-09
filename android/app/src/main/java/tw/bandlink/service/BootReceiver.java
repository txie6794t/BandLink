package tw.bandlink.service;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Start the band service after a reboot or an app update. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(final Context c, final Intent i) {
        final String a = i.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) {
            BandService.start(c);
        }
    }
}

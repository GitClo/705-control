package sk.sochan.control705.ui;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.PowerManager;
import android.provider.Settings;
import android.widget.Toast;

import sk.sochan.control705.R;

/** Asks Android not to restrict the app in the background (Doze would cut the radio link). */
final class BatteryExemption {

    private BatteryExemption() {
    }

    static void ask(Activity activity) {
        PowerManager pm = activity.getSystemService(PowerManager.class);
        if (pm.isIgnoringBatteryOptimizations(activity.getPackageName())) {
            Toast.makeText(activity, R.string.battery_already, Toast.LENGTH_SHORT).show();
            return;
        }
        activity.startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:" + activity.getPackageName())));
    }
}

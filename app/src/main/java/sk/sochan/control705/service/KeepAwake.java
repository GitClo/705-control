package sk.sochan.control705.service;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.PowerManager;

/** Keeps Wi-Fi fast and the CPU running while connected, also with the screen off. */
final class KeepAwake {

    private final Context context;
    private WifiManager.WifiLock lowLatency;
    private WifiManager.WifiLock highPerformance;
    private PowerManager.WakeLock cpu;

    KeepAwake(Context context) {
        this.context = context.getApplicationContext();
    }

    @SuppressWarnings("deprecation")
    void acquire() {
        if (cpu != null) {
            return;
        }
        WifiManager wifi = context.getSystemService(WifiManager.class);
        lowLatency = wifi.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "705:radio");
        lowLatency.setReferenceCounted(false);
        lowLatency.acquire();
        // No effect from Android 14 on, still helps older versions with the screen off
        highPerformance = wifi.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "705:radio-hp");
        highPerformance.setReferenceCounted(false);
        highPerformance.acquire();

        PowerManager power = context.getSystemService(PowerManager.class);
        cpu = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "705:radio");
        cpu.setReferenceCounted(false);
        cpu.acquire();
    }

    void release() {
        if (cpu == null) {
            return;
        }
        lowLatency.release();
        highPerformance.release();
        cpu.release();
        lowLatency = null;
        highPerformance = null;
        cpu = null;
    }
}

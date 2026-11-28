package sk.sochan.control705.service;

import java.io.IOException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import sk.sochan.control705.app.AppSettings;
import sk.sochan.control705.log.DiagLog;
import sk.sochan.control705.logbook.LiveStatus;
import sk.sochan.control705.logbook.WavelogClient;
import sk.sochan.control705.radio.Level;
import sk.sochan.control705.radio.MeterScale;
import sk.sochan.control705.rig.Rig;
import sk.sochan.control705.rig.RigState;

/**
 * Tells Wavelog where the radio is tuned (Live QSO), like WaveLogGate does
 * from a PC. Looks at the radio twice a second on its own thread, so a slow
 * or unreachable server never holds up the radio.
 */
final class WavelogReporter {

    private static final String TAG = "wavelog";
    private static final int CHECK_MS = 500;

    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private final LiveStatus status = new LiveStatus();
    private ScheduledFuture<?> checks;
    /** Worker thread only. */
    private boolean failing;
    /** What the running reporter was started with, to skip restarts that change nothing. */
    private Rig rig;
    private String config = "";

    /** Starts reporting this radio, if Wavelog is set up; with new settings it starts over. */
    synchronized void start(final Rig rig, AppSettings settings) {
        boolean wanted = settings.wavelogEnabled() && !settings.wavelogUrl().isEmpty()
                && !settings.wavelogKey().isEmpty();
        String config = wanted ? settings.wavelogUrl() + "\n" + settings.wavelogKey() + "\n"
                + settings.wavelogRadioName() : "";
        if (rig == this.rig && config.equals(this.config)) {
            return;
        }
        stop();
        this.rig = rig;
        this.config = config;
        if (!wanted) {
            return;
        }
        final WavelogClient client = new WavelogClient(settings.wavelogUrl(), settings.wavelogKey());
        final String radioName = settings.wavelogRadioName();
        worker.execute(new Runnable() {
            @Override
            public void run() {
                status.forget(); // the new server or name gets the current state
                failing = false;
            }
        });
        checks = worker.scheduleWithFixedDelay(new Runnable() {
            @Override
            public void run() {
                check(rig.snapshot(), client, radioName);
            }
        }, CHECK_MS, CHECK_MS, TimeUnit.MILLISECONDS);
        DiagLog.i(TAG, "Live QSO on, radio \"" + radioName + "\"");
    }

    synchronized void stop() {
        if (checks != null) {
            checks.cancel(false);
            checks = null;
        }
        rig = null;
        config = "";
    }

    /** On the worker thread. */
    private void check(RigState s, WavelogClient client, String radioName) {
        if (s.poweredOn != RigState.YES) {
            return;
        }
        LiveStatus.Report r = status.update(s.frequency, s.mode, s.dataMode, watts(s), System.currentTimeMillis());
        if (r == null) {
            return;
        }
        try {
            client.sendRadio(radioName, r.hz, r.mode, r.watts);
            status.sent(r);
            if (failing) {
                DiagLog.i(TAG, "Wavelog reachable again");
                failing = false;
            }
        } catch (IOException e) {
            // Logged once per outage, not every retry
            if (!failing) {
                DiagLog.i(TAG, "Wavelog: " + e.getMessage());
                failing = true;
            }
        }
    }

    /** The power setting in whole watts, -1 before the radio told us. */
    private static int watts(RigState s) {
        int setting = s.level(Level.RF_POWER);
        if (setting < 0 || s.vd <= 0) {
            return -1;
        }
        return (int) Math.round(MeterScale.rfPowerWatts(setting, MeterScale.maxWatts(s.vd)));
    }
}

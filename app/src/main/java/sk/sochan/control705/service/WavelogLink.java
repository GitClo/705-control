package sk.sochan.control705.service;

import java.io.IOException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import sk.sochan.control705.app.AppSettings;
import sk.sochan.control705.log.DiagLog;
import sk.sochan.control705.logbook.LiveStatus;
import sk.sochan.control705.logbook.Qso;
import sk.sochan.control705.logbook.WavelogClient;
import sk.sochan.control705.radio.Level;
import sk.sochan.control705.radio.MeterScale;
import sk.sochan.control705.rig.Rig;
import sk.sochan.control705.rig.RigState;

/**
 * The app's side of Wavelog: tells it where the radio is tuned (Live QSO,
 * like WaveLogGate does from a PC) and logs QSOs. Everything runs on one
 * thread of its own, so a slow or unreachable server never holds up the
 * radio or the screen.
 */
final class WavelogLink {

    private static final String TAG = "wavelog";
    private static final int CHECK_MS = 500;

    /** The result of logging a QSO, on the worker thread; error is null when Wavelog took it. */
    interface Logged {
        void onLogged(Qso qso, String error);
    }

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
        int watts = MeterScale.logWatts(s.level(Level.RF_POWER), s.vd);
        LiveStatus.Report r = status.update(s.frequency, s.mode, s.dataMode, watts, System.currentTimeMillis());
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

    /** Logs a QSO into the station location chosen in the settings. */
    void log(final Qso qso, AppSettings settings, final Logged result) {
        final WavelogClient client = new WavelogClient(settings.wavelogUrl(), settings.wavelogKey());
        final int station = settings.wavelogStationId();
        worker.execute(new Runnable() {
            @Override
            public void run() {
                String error = null;
                try {
                    client.logQso(station, qso);
                    DiagLog.i(TAG, "logged " + qso.call);
                } catch (IOException e) {
                    error = e.getMessage();
                    DiagLog.i(TAG, "not logged " + qso.call + ": " + error);
                }
                result.onLogged(qso, error);
            }
        });
    }

    /** For good: a QSO being logged still goes out, then the thread ends. */
    void close() {
        stop();
        worker.shutdown();
    }
}

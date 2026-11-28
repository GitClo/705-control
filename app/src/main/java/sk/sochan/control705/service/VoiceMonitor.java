package sk.sochan.control705.service;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

import sk.sochan.control705.log.DiagLog;
import sk.sochan.control705.vad.SileroVad;
import sk.sochan.control705.vad.VoiceDetector;

/**
 * Runs the voice detector on its own thread, so audio packets never wait
 * for the model. Tells the listener when "voice" or "audio" changes.
 */
final class VoiceMonitor {

    interface Listener {
        /** On the monitor's thread. */
        void onVoiceChanged(VoiceDetector.Result r);
    }

    private static final String TAG = "voice";

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Listener listener;
    private SileroVad model;
    private VoiceDetector detector;
    private volatile VoiceDetector.Result latest;
    private boolean failed;

    VoiceMonitor(Listener listener) {
        this.listener = listener;
    }

    /** Last window's result, null before the first. */
    VoiceDetector.Result latest() {
        return latest;
    }

    /** For a new connection; the model is loaded once, on the worker. */
    void start(final byte[] modelBytes, final int sampleRate) {
        worker.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    if (model == null) {
                        model = new SileroVad(modelBytes);
                    }
                    model.reset();
                    detector = new VoiceDetector(sampleRate, model);
                } catch (Exception | UnsatisfiedLinkError e) {
                    // Without the model the app works as before, just without voice detection
                    failed = true;
                    DiagLog.i(TAG, "voice detection off: " + e);
                }
            }
        });
    }

    /** From the network thread, for every audio packet. */
    void feed(final byte[] pcm) {
        run(new Runnable() {
            @Override
            public void run() {
                if (detector == null || failed) {
                    return;
                }
                try {
                    VoiceDetector.Result r = detector.process(pcm);
                    if (r == null) {
                        return;
                    }
                    VoiceDetector.Result before = latest;
                    latest = r;
                    if (before == null || before.voice != r.voice || before.audio != r.audio) {
                        if (before != null && before.audio != r.audio) {
                            DiagLog.i(TAG, r.audio ? String.format(Locale.US, "audio (%.0f dB)", r.levelDb)
                                    : "silence (squelch closed)");
                        }
                        if (before != null && before.voice != r.voice) {
                            DiagLog.i(TAG, r.voice ? String.format(Locale.US, "voice (p %.2f, %.0f dB)",
                                    r.probability, r.levelDb) : "voice ended");
                        }
                        listener.onVoiceChanged(r);
                    }
                } catch (Exception e) {
                    failed = true;
                    DiagLog.i(TAG, "voice detection failed: " + e);
                }
            }
        });
    }

    /** On the worker; after close() the session's last packets are dropped. */
    private void run(Runnable task) {
        try {
            worker.execute(task);
        } catch (RejectedExecutionException e) {
            // closed
        }
    }

    /** For good: frees the model and lets the worker thread go. */
    void close() {
        worker.execute(new Runnable() {
            @Override
            public void run() {
                if (model != null) {
                    try {
                        model.close();
                    } catch (Exception e) {
                        DiagLog.i(TAG, "closing the voice model: " + e);
                    }
                    model = null;
                }
                detector = null;
            }
        });
        worker.shutdown();
    }
}

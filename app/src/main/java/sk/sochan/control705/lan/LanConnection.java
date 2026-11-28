package sk.sochan.control705.lan;

import java.io.IOException;
import java.net.InetAddress;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import sk.sochan.control705.log.DiagLog;

/**
 * Connection to the radio's network server: control, CI-V and audio
 * streams. All protocol work happens on one event loop thread; the public
 * methods may be called from any thread.
 */
public final class LanConnection {

    public interface Listener {
        void onProgress(String message);

        /**
         * The connection is unusable, close it. retry: connecting again may
         * help (radio rebooting, Wi-Fi hiccup); false for e.g. a wrong password.
         */
        void onFailed(String message, boolean retry);

        /** CI-V frames can be sent now. */
        void onReady(String radioName, int civAddress);

        /** One or more CI-V frames, as they came. */
        void onCivData(byte[] data);

        /** 16 bit little-endian mono PCM at the sample rate in the settings. */
        void onRxAudio(byte[] pcm);
    }

    private static final String TAG = "link";
    private static final int CONNECT_TIMEOUT_MS = 15000;
    /** How long the radio may take to drop a session of ours that wasn't logged out. */
    private static final int OLD_SESSION_WAIT_MS = 90000;
    /** Nothing at all from the radio for this long: the connection is dead. */
    private static final int SILENCE_TIMEOUT_MS = 8000;
    private static final int DEFAULT_CIV_ADDRESS = 0xa4;

    private final ConnectionSettings settings;
    private final SocketBinder binder;
    private final Listener listener;
    private final ScheduledExecutorService loop;

    // Created and used on the event loop; volatile for stats()
    private volatile ControlSession control;
    private volatile CivSession civ;
    private volatile AudioSession audio;
    private InetAddress radioAddress;
    private long openedAt;
    private boolean finished;

    private volatile boolean ready;

    public LanConnection(ConnectionSettings settings, SocketBinder binder, Listener listener) {
        this.settings = settings;
        this.binder = binder;
        this.listener = listener;
        this.loop = Executors.newSingleThreadScheduledExecutor(new ThreadFactory() {
            @Override
            public Thread newThread(Runnable r) {
                return new Thread(r, "lan");
            }
        });
    }

    public boolean isReady() {
        return ready;
    }

    /** Starts connecting. Progress and the outcome come through the listener. */
    public void open() {
        loop.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    startControl();
                } catch (IOException e) {
                    fail("Connection failed: " + e.getMessage(), true);
                }
            }
        });
        loop.schedule(new Runnable() {
            @Override
            public void run() {
                checkConnected();
            }
        }, CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        loop.scheduleWithFixedDelay(new Runnable() {
            @Override
            public void run() {
                checkSilence();
            }
        }, 2, 2, TimeUnit.SECONDS);
    }

    public void sendCiv(final byte[] frame) {
        if (!ready) {
            return;
        }
        post(new Runnable() {
            @Override
            public void run() {
                if (ready) {
                    civ.sendFrame(frame);
                }
            }
        });
    }

    public void sendAudio(final byte[] pcm) {
        if (!ready) {
            return;
        }
        post(new Runnable() {
            @Override
            public void run() {
                if (ready) {
                    audio.sendPcm(pcm);
                }
            }
        });
    }

    /** One line per stream, for the diagnostics screen. */
    public String stats() {
        ControlSession c = control;
        CivSession v = civ;
        AudioSession a = audio;
        StringBuilder sb = new StringBuilder();
        if (c != null) {
            sb.append(c.stats()).append('\n');
        }
        if (v != null) {
            sb.append(v.stats()).append(", CI-V frames in ").append(v.framesIn)
                    .append(" out ").append(v.framesOut).append('\n');
        }
        if (a != null) {
            sb.append(a.stats()).append('\n');
        }
        return sb.toString();
    }

    /**
     * Logs out and closes all streams. Waits up to a second for the goodbye
     * packets to go out; don't call it from the main thread.
     */
    public void close() {
        Future<?> done = post(new Runnable() {
            @Override
            public void run() {
                finished = true;
                ready = false;
                if (audio != null) {
                    audio.close();
                }
                if (civ != null) {
                    civ.close();
                }
                if (control != null) {
                    control.close();
                }
            }
        });
        try {
            if (done != null) {
                done.get(1, TimeUnit.SECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException e) {
            DiagLog.i(TAG, "close: " + e);
        }
        loop.shutdownNow();
        DiagLog.i(TAG, "closed");
    }

    // ------------------------------------------------------------------
    // Event loop

    private void startControl() throws IOException {
        openedAt = System.currentTimeMillis();
        listener.onProgress("Connecting to " + settings.host + "…");
        DiagLog.i(TAG, "connecting to " + settings.host + ":" + settings.controlPort + " as " + settings.username
                + ", " + settings.sampleRate + " Hz");
        radioAddress = InetAddress.getByName(settings.host);

        civ = new CivSession(loop, new CivSession.Listener() {
            @Override
            public void onCivReady() {
                civReady();
            }

            @Override
            public void onCivData(byte[] data) {
                listener.onCivData(data);
            }
        });
        audio = new AudioSession(loop, new AudioSession.Listener() {
            @Override
            public void onRxAudio(byte[] pcm) {
                listener.onRxAudio(pcm);
            }
        });
        // Bound first: the stream request tells the radio these ports
        civ.bind(binder);
        audio.bind(binder);

        control = new ControlSession(loop, settings, civ.localPort(), audio.localPort(), new ControlSession.Listener() {
            @Override
            public void onProgress(String message) {
                DiagLog.i(TAG, message);
                listener.onProgress(message);
            }

            @Override
            public void onFailed(String message, boolean retry) {
                fail(message, retry);
            }

            @Override
            public void onStreamsGranted(int civPort, int audioPort) {
                startStreams(civPort, audioPort);
            }
        });
        control.bind(binder);
        control.start(radioAddress, settings.controlPort);
    }

    private void startStreams(int civPort, int audioPort) {
        if (finished) {
            return;
        }
        DiagLog.i(TAG, "radio streams: civ " + civPort + ", audio " + audioPort);
        try {
            civ.start(radioAddress, civPort);
            audio.start(radioAddress, audioPort);
        } catch (IOException e) {
            fail("Could not open the CI-V/audio streams: " + e.getMessage(), true);
        }
    }

    private void civReady() {
        RadioInfo r = control.radio();
        String name = r != null ? r.name : "";
        int address = r != null && r.civAddress != 0 ? r.civAddress : DEFAULT_CIV_ADDRESS;
        ready = true;
        DiagLog.i(TAG, "CI-V ready, " + name + " at 0x" + Integer.toHexString(address));
        listener.onProgress("Connected: " + name);
        listener.onReady(name, address);
    }

    private void checkConnected() {
        if (ready || finished) {
            return;
        }
        boolean waitingForRadio = control != null && control.waitingForOldSession()
                && System.currentTimeMillis() - openedAt < OLD_SESSION_WAIT_MS;
        if (waitingForRadio) {
            loop.schedule(new Runnable() {
                @Override
                public void run() {
                    checkConnected();
                }
            }, 2, TimeUnit.SECONDS);
        } else if (control != null && control.heardFromRadio()) {
            fail("The radio answers but did not open CI-V (login, or another client using it?)", true);
        } else {
            fail("No answer from " + settings.host + ":" + settings.controlPort
                    + " (Network Control on? right IP address?)", true);
        }
    }

    private void checkSilence() {
        if (!ready || finished) {
            return;
        }
        long quiet = System.currentTimeMillis() - control.lastHeardAt();
        if (quiet > SILENCE_TIMEOUT_MS) {
            fail("Lost the connection to the radio (no answer for " + quiet / 1000 + " s)", true);
        }
    }

    private void fail(String message, boolean retry) {
        if (finished) {
            return;
        }
        finished = true;
        ready = false;
        DiagLog.i(TAG, "error: " + message);
        listener.onFailed(message, retry);
    }

    /** Runs the task on the event loop, or not at all once it's shut down. */
    private Future<?> post(Runnable task) {
        try {
            return loop.submit(task);
        } catch (RejectedExecutionException e) {
            return null;
        }
    }
}

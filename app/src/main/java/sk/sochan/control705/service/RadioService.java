package sk.sochan.control705.service;

import android.Manifest;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Network;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import sk.sochan.control705.R;
import sk.sochan.control705.app.AppSettings;
import sk.sochan.control705.audio.RxRecorder;
import sk.sochan.control705.lan.ConnectionSettings;
import sk.sochan.control705.log.DiagLog;
import sk.sochan.control705.logbook.Qso;
import sk.sochan.control705.radio.Mode;
import sk.sochan.control705.rig.Rig;
import sk.sochan.control705.rig.RigState;
import sk.sochan.control705.vad.VoiceDetector;

/**
 * Keeps the connection to the radio alive with the screen off: a foreground
 * service with Wi-Fi and wake locks. Reaches the radio over the network
 * RadioNetwork picks (its Wi-Fi, or a VPN from elsewhere) and reconnects
 * by itself when the link drops (radio rebooting, network gone). Also owns what works on the
 * receive audio and the radio's state in the background: recording, voice
 * detection and the Wavelog link.
 */
public class RadioService extends Service {

    public static final int DISCONNECTED = 0;
    public static final int CONNECTING = 1;
    public static final int CONNECTED = 2;

    static final String ACTION_STOP = "sk.sochan.control705.STOP";

    private static final String TAG = "service";
    private static final int RECONNECT_DELAY_MS = 3000;
    private static final int MAX_RECONNECTS = 40;
    /** A session that lasted this long worked: count reconnects from zero again. */
    private static final int STABLE_SESSION_MS = 60000;
    /** How long a logout may take when the app is closed. */
    private static final int LOGOUT_WAIT_MS = 1000;

    /** UI callbacks, always on the main thread. */
    public interface Client {
        void onLinkState(int state, String message, boolean error);

        void onRigChanged();

        void onSweep(byte[] pixels, long startHz, long endHz, int mode, boolean outOfRange);

        void onRigEvent(int event, String detail);

        /** Someone is talking in the receive audio, or not any more. */
        void onVoice(boolean voice);
    }

    public class LocalBinder extends Binder {
        public RadioService service() {
            return RadioService.this;
        }
    }

    private final IBinder binder = new LocalBinder();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Client client;

    private RadioNetwork radioNetwork;
    private KeepAwake keepAwake;
    private StatusNotification notification;

    // Main thread
    private RadioSession session;
    private Network network;
    private int linkState = DISCONNECTED;
    private String lastMessage = "";
    private boolean lastWasError;
    /** The user wants to be connected: keep reconnecting until they say otherwise. */
    private boolean wanted;
    private int reconnects;
    private long connectedAt;
    private boolean muted;
    private RxRecorder recorder;
    private VoiceMonitor voice;
    private final WavelogLink wavelog = new WavelogLink();
    private byte[] voiceModel;
    private float volume = 1f;
    private boolean rigChangePosted;

    private final Runnable reconnect = new Runnable() {
        @Override
        public void run() {
            if (wanted && session == null && network != null) {
                startSession(network);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        notification = new StatusNotification(this);
        keepAwake = new KeepAwake(this);
        recorder = new RxRecorder(this);
        voice = new VoiceMonitor(new VoiceMonitor.Listener() {
            @Override
            public void onVoiceChanged(final VoiceDetector.Result r) {
                Rig rig = rig();
                if (rig != null) {
                    rig.setVoice(r.voice); // the scan keeps channels with voice
                }
                onMain(new Runnable() {
                    @Override
                    public void run() {
                        if (client != null) {
                            client.onVoice(r.voice);
                        }
                    }
                });
            }
        });
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            disconnect();
        } else {
            notification.startForeground(lastMessage);
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        disconnectAndWait();
        stopSelf();
    }

    @Override
    public void onDestroy() {
        disconnectAndWait();
        // Their threads would outlive the service, one more set per start
        recorder.close();
        voice.close();
        wavelog.close();
        super.onDestroy();
    }

    // ------------------------------------------------------------------
    // For the UI

    public void setClient(Client c) {
        client = c;
        if (c != null) {
            c.onLinkState(linkState, lastMessage, lastWasError);
        }
    }

    /**
     * Forgets the client if it's the current one. An older activity can be
     * destroyed after a newer one took over; it must not unhook the new one.
     */
    public boolean removeClient(Client c) {
        if (client != c) {
            return false;
        }
        client = null;
        return true;
    }

    public int linkState() {
        return linkState;
    }

    /** Null while not connected. */
    public Rig rig() {
        RadioSession s = session;
        return s != null ? s.rig() : null;
    }

    public String linkStats() {
        RadioSession s = session;
        return s != null ? s.stats() : "";
    }

    public boolean isMuted() {
        return muted;
    }

    public void setMuted(boolean m) {
        muted = m;
        if (session != null) {
            session.setMuted(m);
        }
    }

    public float volume() {
        return volume;
    }

    public void setVolume(float v) {
        volume = v;
        if (session != null) {
            session.setVolume(v);
        }
    }

    /** The result of logging a QSO; error is null when Wavelog took it. */
    public interface QsoLogged {
        void onLogged(Qso qso, String error);
    }

    /** Logs the QSO to Wavelog; the result comes on the main thread. */
    public void logQso(Qso qso, final QsoLogged result) {
        wavelog.log(qso, new AppSettings(this), new WavelogLink.Logged() {
            @Override
            public void onLogged(final Qso q, final String error) {
                onMain(new Runnable() {
                    @Override
                    public void run() {
                        result.onLogged(q, error);
                    }
                });
            }
        });
    }

    /** Picks up changed Wavelog settings while connected. */
    public void applyWavelogSettings() {
        Rig r = rig();
        if (r != null && linkState == CONNECTED) {
            wavelog.start(r, new AppSettings(this));
        }
    }

    /** The voice detector's last window, null before the first. */
    public VoiceDetector.Result voice() {
        return voice.latest();
    }

    public boolean isRecording() {
        return recorder.isRecording();
    }

    /**
     * Records the receive audio; the file name tells when, where and what,
     * e.g. 705_20261129-004512_439.583300_FM. Returns the file name.
     */
    public String startRecording() throws IOException {
        StringBuilder name = new StringBuilder("705_")
                .append(new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()));
        Rig r = rig();
        RigState st = r != null ? r.snapshot() : null;
        if (st != null && st.frequency > 0) {
            name.append(String.format(Locale.US, "_%.6f", st.frequency / 1e6));
            if (st.mode >= 0) {
                name.append('_').append(Mode.name(st.mode)).append(st.dataMode ? "-D" : "");
            }
        }
        recorder.start(name.toString(), new AppSettings(this).connection().sampleRate);
        return name + ".wav";
    }

    /** Returns the file name, or null if nothing was recording. */
    public String stopRecording() {
        return recorder.stop();
    }

    /** PTT, with the phone's microphone when it may be used. */
    public void ptt(boolean on) {
        if (session != null) {
            boolean mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
            session.transmit(on, mic);
        }
    }

    public void powerOff() {
        Rig r = rig();
        if (r != null) {
            r.powerOff();
        }
    }

    public void powerOn() {
        Rig r = rig();
        if (r != null) {
            r.powerOn();
        }
    }

    /** Call startForegroundService() right before this. */
    public void connect() {
        if (linkState != DISCONNECTED) {
            return;
        }
        wanted = true;
        reconnects = 0;
        setLinkState(CONNECTING, getString(R.string.waiting_network), false);
        keepAwake.acquire();
        // Made anew each time: the choice depends on the radio's address
        radioNetwork = new RadioNetwork(this, main, new AppSettings(this).radioHost(),
                new RadioNetwork.Listener() {
                    @Override
                    public void onNetwork(Network n) {
                        if (n != null) {
                            networkAvailable(n);
                        } else {
                            networkLost();
                        }
                    }

                    @Override
                    public void onUnavailable() {
                        fail(getString(R.string.network_unavailable));
                    }
                });
        radioNetwork.request();
    }

    public void disconnect() {
        logOut();
    }

    // ------------------------------------------------------------------
    // Connection

    /** RadioNetwork calls only on a real change (network, or whether to bind to it): start over. */
    private void networkAvailable(Network n) {
        if (!wanted) {
            return;
        }
        DiagLog.i(TAG, "using " + radioNetwork.describe(n));
        network = n;
        main.removeCallbacks(reconnect);
        closeSession(false);
        startSession(n);
    }

    private void networkLost() {
        if (network == null) {
            return;
        }
        DiagLog.i(TAG, "network lost");
        closeSession(false);
        network = null;
        if (wanted) {
            // Still registered: networkAvailable() comes again when a network is back
            setLinkState(CONNECTING, getString(R.string.network_lost), true);
        }
    }

    private void startSession(Network n) {
        final RadioSession[] self = new RadioSession[1];
        ConnectionSettings settings = new AppSettings(this).connection();
        voice.start(voiceModel(), settings.sampleRate);
        RadioSession s = new RadioSession(settings, radioNetwork.binder(), new RadioSession.RxTap() {
                    @Override
                    public void onRxAudio(byte[] pcm) {
                        recorder.write(pcm);
                        voice.feed(pcm);
                    }
                },
                new RadioSession.Listener() {
                    @Override
                    public void onProgress(final String message) {
                        onMain(new Runnable() {
                            @Override
                            public void run() {
                                if (session == self[0] && linkState == CONNECTING) {
                                    setLinkState(CONNECTING, message, false);
                                }
                            }
                        });
                    }

                    @Override
                    public void onConnected(final String radioName) {
                        onMain(new Runnable() {
                            @Override
                            public void run() {
                                if (session == self[0]) {
                                    connectedAt = SystemClock.elapsedRealtime();
                                    setLinkState(CONNECTED, radioName, false);
                                    wavelog.start(self[0].rig(), new AppSettings(RadioService.this));
                                }
                            }
                        });
                    }

                    @Override
                    public void onFailed(final String message, final boolean retry) {
                        onMain(new Runnable() {
                            @Override
                            public void run() {
                                if (session == self[0]) {
                                    sessionFailed(message, retry);
                                }
                            }
                        });
                    }

                    @Override
                    public void onRigChanged() {
                        postRigChanged();
                    }

                    @Override
                    public void onSweep(final byte[] pixels, final long startHz, final long endHz, final int mode,
                                        final boolean outOfRange) {
                        onMain(new Runnable() {
                            @Override
                            public void run() {
                                if (client != null) {
                                    client.onSweep(pixels, startHz, endHz, mode, outOfRange);
                                }
                            }
                        });
                    }

                    @Override
                    public void onRigEvent(final int event, final String detail) {
                        onMain(new Runnable() {
                            @Override
                            public void run() {
                                if (event == Rig.EVENT_NOT_LISTENING) {
                                    // A fresh login is the only cure (docs/PROTOCOL.md 1.9)
                                    if (session == self[0]) {
                                        sessionFailed(getString(R.string.radio_not_listening), true);
                                    }
                                    return;
                                }
                                rigEvent(event, detail);
                            }
                        });
                    }
                });
        self[0] = s;
        s.setVolume(volume);
        s.setMuted(muted);
        session = s;
        s.open();
    }

    /** Silero VAD from the assets, read once; empty if missing (no voice detection then). */
    private byte[] voiceModel() {
        if (voiceModel == null) {
            try (InputStream in = getAssets().open("silero_vad.onnx")) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[65536];
                for (int n; (n = in.read(buf)) > 0; ) {
                    out.write(buf, 0, n);
                }
                voiceModel = out.toByteArray();
            } catch (IOException e) {
                DiagLog.i(TAG, "no voice model: " + e.getMessage());
                voiceModel = new byte[0];
            }
        }
        return voiceModel;
    }

    private void sessionFailed(String message, boolean retry) {
        closeSession(false);
        // Not at connect time: a radio that grants the streams but ignores us
        // would otherwise be retried forever
        if (connectedAt > 0 && SystemClock.elapsedRealtime() - connectedAt > STABLE_SESSION_MS) {
            reconnects = 0;
        }
        connectedAt = 0;
        if (retry && wanted && reconnects < MAX_RECONNECTS) {
            reconnects++;
            DiagLog.i(TAG, "reconnect " + reconnects + " in " + RECONNECT_DELAY_MS + " ms");
            setLinkState(CONNECTING, getString(R.string.reconnecting, reconnects, message), true);
            main.postDelayed(reconnect, RECONNECT_DELAY_MS);
        } else {
            fail(message);
        }
    }

    private void rigEvent(int event, String detail) {
        if (event == Rig.EVENT_TX_REFUSED || event == Rig.EVENT_POWERED_OFF) {
            ptt(false); // don't leave PTT and the microphone on
        }
        if (client != null) {
            client.onRigEvent(event, detail);
        }
    }

    private void fail(String message) {
        if (linkState == DISCONNECTED) {
            return;
        }
        DiagLog.i(TAG, "error: " + message);
        logOut();
        setLinkState(DISCONNECTED, message, true);
    }

    /** Ends everything; returns the thread that logs out, or null. */
    private Thread logOut() {
        wanted = false;
        main.removeCallbacks(reconnect);
        if (linkState == DISCONNECTED && session == null) {
            return null;
        }
        recorder.stop();
        Thread closing = closeSession(true);
        network = null;
        keepAwake.release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
        setLinkState(DISCONNECTED, getString(R.string.disconnected), false);
        return closing;
    }

    /**
     * The process may die right after the app is swiped away. Give the logout
     * a moment to reach the radio, or it keeps our session for about a minute.
     */
    private void disconnectAndWait() {
        Thread closing = logOut();
        if (closing != null) {
            try {
                closing.join(LOGOUT_WAIT_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /**
     * Closes the session in the background (logging out waits for the
     * network). With releaseNetwork the network request goes only after the
     * logout went out on it.
     */
    private Thread closeSession(final boolean releaseNetwork) {
        final RadioSession s = session;
        final RadioNetwork n = releaseNetwork ? radioNetwork : null;
        session = null;
        wavelog.stop();
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                if (s != null) {
                    s.close();
                }
                if (n != null) {
                    n.release();
                }
            }
        }, "radio-close");
        t.start();
        return t;
    }

    private void setLinkState(int state, String message, boolean error) {
        linkState = state;
        lastMessage = message;
        lastWasError = error;
        if (state != DISCONNECTED) {
            notification.update(message);
        }
        if (client != null) {
            client.onLinkState(state, message, error);
        }
    }

    /** At most one pending UI refresh for rig changes. */
    private void postRigChanged() {
        synchronized (this) {
            if (rigChangePosted) {
                return;
            }
            rigChangePosted = true;
        }
        main.post(new Runnable() {
            @Override
            public void run() {
                synchronized (RadioService.this) {
                    rigChangePosted = false;
                }
                if (client != null) {
                    client.onRigChanged();
                }
            }
        });
    }

    private void onMain(Runnable r) {
        main.post(r);
    }
}

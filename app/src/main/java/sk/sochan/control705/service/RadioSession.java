package sk.sochan.control705.service;

import sk.sochan.control705.audio.RxAudio;
import sk.sochan.control705.audio.RxRecorder;
import sk.sochan.control705.audio.TxAudio;
import sk.sochan.control705.lan.ConnectionSettings;
import sk.sochan.control705.lan.LanConnection;
import sk.sochan.control705.lan.SocketBinder;
import sk.sochan.control705.rig.Rig;

/** One connection to the radio: network link, rig control and audio, wired together. */
final class RadioSession {

    /** Called on the session's own threads. */
    interface Listener {
        void onProgress(String message);

        void onConnected(String radioName);

        void onFailed(String message, boolean retry);

        void onRigChanged();

        void onSweep(byte[] pixels, long startHz, long endHz, int mode, boolean outOfRange);

        void onRigEvent(int event, String detail);
    }

    private final LanConnection link;
    private final Rig rig;
    private final RxAudio rxAudio;
    private final TxAudio txAudio;

    /** recorder belongs to the service: a recording goes on across reconnects. */
    RadioSession(ConnectionSettings settings, SocketBinder binder, final RxRecorder recorder,
                 final Listener listener) {
        rxAudio = new RxAudio(settings.sampleRate);
        link = new LanConnection(settings, binder, new LanConnection.Listener() {
            @Override
            public void onProgress(String message) {
                listener.onProgress(message);
            }

            @Override
            public void onFailed(String message, boolean retry) {
                listener.onFailed(message, retry);
            }

            @Override
            public void onReady(String radioName, int civAddress) {
                rig.start(radioName, civAddress);
                listener.onConnected(radioName);
            }

            @Override
            public void onCivData(byte[] data) {
                rig.onCivData(data);
            }

            @Override
            public void onRxAudio(byte[] pcm) {
                rxAudio.play(pcm);
                recorder.write(pcm);
            }
        });
        rig = new Rig(new Rig.Sender() {
            @Override
            public void sendCiv(byte[] frame) {
                link.sendCiv(frame);
            }
        }, new Rig.Listener() {
            @Override
            public void onStateChanged() {
                listener.onRigChanged();
            }

            @Override
            public void onSweep(byte[] pixels, long startHz, long endHz, int mode, boolean outOfRange) {
                listener.onSweep(pixels, startHz, endHz, mode, outOfRange);
            }

            @Override
            public void onEvent(int event, String detail) {
                listener.onRigEvent(event, detail);
            }
        });
        txAudio = new TxAudio(settings.sampleRate, new TxAudio.Sink() {
            @Override
            public void send(byte[] pcm) {
                link.sendAudio(pcm);
            }
        });
    }

    void open() {
        link.open();
    }

    Rig rig() {
        return rig;
    }

    String stats() {
        return link.stats();
    }

    void setMuted(boolean muted) {
        rxAudio.setMuted(muted);
    }

    void setVolume(float volume) {
        rxAudio.setVolume(volume);
    }

    /** PTT with the phone's microphone; the caller checked the permission. */
    void transmit(boolean on, boolean withMicrophone) {
        if (on && withMicrophone) {
            txAudio.start();
        }
        rig.setPtt(on);
        if (!on) {
            txAudio.stop();
        }
    }

    /** Logs out first (what the radio needs to see), then stops the rest. Blocks for a moment. */
    void close() {
        link.close();
        rig.stop();
        txAudio.stop();
        rxAudio.release();
    }
}

package sk.sochan.control705.audio;

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

import java.util.Arrays;

import sk.sochan.control705.log.DiagLog;

/** The phone's microphone to the radio, only while transmitting. Needs RECORD_AUDIO. */
public final class TxAudio {

    public interface Sink {
        /** 20 ms of 16 bit mono PCM. */
        void send(byte[] pcm);
    }

    private static final String TAG = "audio";

    private final int sampleRate;
    private final Sink sink;
    private AudioRecord recorder;
    private Thread thread;
    private volatile boolean running;

    public TxAudio(int sampleRate, Sink sink) {
        this.sampleRate = sampleRate;
        this.sink = sink;
    }

    @SuppressLint("MissingPermission")
    public synchronized void start() {
        if (running) {
            return;
        }
        final int frameBytes = sampleRate / 50 * 2;
        int min = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        try {
            recorder = new AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(min, frameBytes * 4));
            recorder.startRecording();
        } catch (RuntimeException e) {
            DiagLog.i(TAG, "microphone failed: " + e);
            recorder = null;
            return;
        }
        running = true;
        final AudioRecord rec = recorder;
        thread = new Thread(new Runnable() {
            @Override
            public void run() {
                byte[] buf = new byte[frameBytes];
                while (running) {
                    int n = rec.read(buf, 0, buf.length);
                    if (n > 0) {
                        sink.send(Arrays.copyOf(buf, n));
                    } else if (n < 0) {
                        DiagLog.i(TAG, "microphone read error " + n);
                        return;
                    }
                }
            }
        }, "tx-audio");
        thread.start();
    }

    public synchronized void stop() {
        if (!running) {
            return;
        }
        running = false;
        try {
            thread.join(200);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        recorder.stop();
        recorder.release();
        recorder = null;
    }
}

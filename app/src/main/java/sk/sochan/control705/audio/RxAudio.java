package sk.sochan.control705.audio;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

import sk.sochan.control705.log.DiagLog;

/** The radio's receive audio on the phone's speaker or headphones. */
public final class RxAudio {

    private static final String TAG = "audio";

    private final AudioTrack track;
    private volatile boolean muted;

    /** 16 bit mono PCM at this rate. */
    public RxAudio(int sampleRate) {
        int min = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        // ~250 ms rides out Wi-Fi jitter and still feels immediate
        int size = Math.max(min * 2, sampleRate / 4 * 2);
        track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build())
                .setAudioFormat(new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build())
                .setBufferSizeInBytes(size)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build();
        track.play();
        DiagLog.i(TAG, "RX audio " + sampleRate + " Hz, buffer " + size + " bytes");
    }

    /** From the network thread, for every audio packet. Never blocks: a full buffer drops the packet. */
    public void play(byte[] pcm) {
        if (!muted) {
            track.write(pcm, 0, pcm.length, AudioTrack.WRITE_NON_BLOCKING);
        }
    }

    public void setMuted(boolean m) {
        muted = m;
        if (m) {
            track.pause();
            track.flush();
        } else {
            track.play();
        }
    }

    /** 0..1 */
    public void setVolume(float volume) {
        track.setVolume(volume);
    }

    public void release() {
        track.stop();
        track.release();
    }
}

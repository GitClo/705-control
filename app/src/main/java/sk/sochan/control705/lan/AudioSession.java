package sk.sochan.control705.lan;

import java.util.Arrays;
import java.util.concurrent.ScheduledExecutorService;

/** The audio stream: 16 bit little-endian mono PCM both ways (docs/PROTOCOL.md 1.7). */
final class AudioSession extends UdpSession {

    interface Listener {
        void onRxAudio(byte[] pcm);
    }

    private static final int MAX_CHUNK = 1364;
    private static final int SHORT_CHUNK = 0xa0;

    private final Listener listener;
    private int audioSeq;

    AudioSession(ScheduledExecutorService loop, Listener listener) {
        super("audio", loop, false);
        this.listener = listener;
    }

    @Override
    protected void onRadioReady() {
        // Audio starts flowing by itself once the control stream granted it
    }

    @Override
    protected void onPacket(byte[] p) {
        if (p.length >= 0x20) {
            listener.onRxAudio(Arrays.copyOfRange(p, Packets.AUDIO_HEADER_SIZE, p.length));
        }
    }

    /** Event loop. */
    void sendPcm(byte[] pcm) {
        for (int off = 0; off < pcm.length; off += MAX_CHUNK) {
            int n = Math.min(MAX_CHUNK, pcm.length - off);
            byte[] p = Packets.create(Packets.AUDIO_HEADER_SIZE + n, Packets.DATA, myId, radioId);
            Wire.put16(p, 0x10, n == SHORT_CHUNK ? 0x9781 : 0x0080);
            Wire.put16be(p, 0x12, audioSeq);
            Wire.put16be(p, 0x16, n);
            System.arraycopy(pcm, off, p, Packets.AUDIO_HEADER_SIZE, n);
            sendTracked(p);
            audioSeq = (audioSeq + 1) & 0xffff;
        }
    }
}

package sk.sochan.control705.audio;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;

/**
 * 16 bit mono PCM into a WAV file. The sizes in the header are filled in
 * on close, so the file needs a channel that can seek. Plain Java.
 */
public final class WavWriter {

    private static final int HEADER_SIZE = 44;

    private final FileChannel channel;
    private final int sampleRate;
    private long dataBytes;

    public WavWriter(FileChannel channel, int sampleRate) throws IOException {
        this.channel = channel;
        this.sampleRate = sampleRate;
        channel.position(0);
        channel.write(header(0));
    }

    /** 16 bit little-endian samples, as the radio sends them. */
    public void write(byte[] pcm) throws IOException {
        channel.write(ByteBuffer.wrap(pcm));
        dataBytes += pcm.length;
    }

    public long seconds() {
        return dataBytes / 2 / sampleRate;
    }

    /** Writes the final sizes and closes the channel. */
    public void close() throws IOException {
        try {
            channel.position(0);
            channel.write(header(dataBytes));
        } finally {
            channel.close();
        }
    }

    private ByteBuffer header(long dataSize) {
        ByteBuffer b = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN);
        tag(b, "RIFF").putInt((int) (HEADER_SIZE - 8 + dataSize));
        tag(b, "WAVE");
        tag(b, "fmt ").putInt(16)
                .putShort((short) 1)        // PCM
                .putShort((short) 1)        // mono
                .putInt(sampleRate)
                .putInt(sampleRate * 2)     // bytes per second
                .putShort((short) 2)        // bytes per frame
                .putShort((short) 16);      // bits per sample
        tag(b, "data").putInt((int) dataSize);
        b.flip();
        return b;
    }

    private static ByteBuffer tag(ByteBuffer b, String fourCc) {
        return b.put(fourCc.getBytes(StandardCharsets.US_ASCII));
    }
}

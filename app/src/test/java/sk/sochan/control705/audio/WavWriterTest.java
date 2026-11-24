package sk.sochan.control705.audio;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;

import org.junit.Test;

public class WavWriterTest {

    @Test
    public void headerHasTheFinalSizes() throws Exception {
        File f = File.createTempFile("wav", ".wav");
        f.deleteOnExit();
        WavWriter w = new WavWriter(new RandomAccessFile(f, "rw").getChannel(), 48000);
        w.write(new byte[960]);
        w.write(new byte[96000]);
        assertEquals(1, w.seconds());
        w.close();

        byte[] file = Files.readAllBytes(f.toPath());
        ByteBuffer b = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(44 + 96960, file.length);
        assertEquals("RIFF", new String(file, 0, 4, "US-ASCII"));
        assertEquals(36 + 96960, b.getInt(4));
        assertEquals("WAVE", new String(file, 8, 4, "US-ASCII"));
        assertEquals(1, b.getShort(20));        // PCM
        assertEquals(1, b.getShort(22));        // mono
        assertEquals(48000, b.getInt(24));
        assertEquals(16, b.getShort(34));
        assertEquals("data", new String(file, 36, 4, "US-ASCII"));
        assertEquals(96960, b.getInt(40));
    }
}

package sk.sochan.control705.vad;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Random;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

/** The detector on synthetic speech, noise, a carrier and silence, all at 48 kHz like the radio. */
public class VoiceDetectorTest {

    private static final int RATE = 48000;
    private static SileroVad model;

    @BeforeClass
    public static void loadModel() throws Exception {
        model = new SileroVad(Files.readAllBytes(Paths.get("src/main/assets/silero_vad.onnx")));
    }

    @AfterClass
    public static void closeModel() throws Exception {
        model.close();
    }

    /** espeak-ng: "CQ CQ this is OM zero ABC calling, five nine, how copy, over." */
    private static short[] speech() throws Exception {
        try (InputStream in = VoiceDetectorTest.class.getResourceAsStream("/vad/speech_48k.wav")) {
            byte[] wav = in.readAllBytes();
            short[] s = new short[(wav.length - 44) / 2];
            for (int i = 0; i < s.length; i++) {
                s[i] = (short) ((wav[44 + 2 * i] & 0xff) | (wav[45 + 2 * i] << 8));
            }
            return s;
        }
    }

    private static short[] noise(int samples, double amplitude, long seed) {
        Random r = new Random(seed);
        short[] s = new short[samples];
        for (int i = 0; i < samples; i++) {
            s[i] = (short) Math.max(-32768, Math.min(32767, r.nextGaussian() * amplitude * 32767));
        }
        return s;
    }

    private static short[] tone(int samples, double hz, double amplitude) {
        short[] s = new short[samples];
        for (int i = 0; i < samples; i++) {
            s[i] = (short) Math.round(amplitude * 32767 * Math.sin(2 * Math.PI * hz * i / RATE));
        }
        return s;
    }

    private static short[] mix(short[] a, short[] b) {
        short[] s = new short[a.length];
        for (int i = 0; i < a.length; i++) {
            s[i] = (short) Math.max(-32768, Math.min(32767, a[i] + b[i]));
        }
        return s;
    }

    /** Feeds the audio in radio-sized packets; returns {voice share, max probability, mean classic}. */
    private static float[] run(short[] audio) throws Exception {
        model.reset();
        VoiceDetector d = new VoiceDetector(RATE, model);
        int windows = 0;
        int voice = 0;
        float maxP = 0;
        float classic = 0;
        int packet = 682; // samples in a 1364 byte packet
        for (int at = 0; at + packet <= audio.length; at += packet) {
            byte[] pcm = new byte[packet * 2];
            for (int i = 0; i < packet; i++) {
                pcm[2 * i] = (byte) audio[at + i];
                pcm[2 * i + 1] = (byte) (audio[at + i] >> 8);
            }
            VoiceDetector.Result r = d.process(pcm);
            if (r != null && r.audio) {
                windows++;
                voice += r.voice ? 1 : 0;
                maxP = Math.max(maxP, r.probability);
                classic += r.classic;
            }
        }
        return new float[]{windows > 0 ? voice / (float) windows : 0, maxP, windows > 0 ? classic / windows : 0};
    }

    @Test
    public void speechIsVoice() throws Exception {
        float[] r = run(speech());
        assertTrue("voice share " + r[0], r[0] > 0.5);
        assertTrue("max probability " + r[1], r[1] > 0.8);
    }

    @Test
    public void noisySpeechIsVoice() throws Exception {
        short[] s = speech();
        float[] r = run(mix(s, noise(s.length, 0.05, 1)));
        assertTrue("voice share " + r[0], r[0] > 0.4);
    }

    @Test
    public void openSquelchNoiseIsNot() throws Exception {
        float[] r = run(noise(RATE * 3, 0.3, 2));
        assertTrue("voice share " + r[0], r[0] < 0.1);
    }

    @Test
    public void carrierIsNot() throws Exception {
        float[] r = run(tone(RATE * 3, 1000, 0.5));
        assertTrue("voice share " + r[0], r[0] < 0.1);
        assertTrue("classic " + r[2], r[2] < 0.3);
    }

    @Test
    public void silenceIsNoAudio() throws Exception {
        float[] r = run(new short[RATE * 2]);
        assertFalse(r[0] > 0);
        assertFalse(r[1] > 0);
    }

    @Test
    public void classicCuesPreferSpeech() throws Exception {
        float speech = run(speech())[2];
        float noise = run(noise(RATE * 3, 0.3, 3))[2];
        assertTrue("speech " + speech + " vs noise " + noise, speech > noise);
        System.out.println("classic: speech " + speech + ", noise " + noise + ", " + Arrays.toString(run(speech())));
    }
}

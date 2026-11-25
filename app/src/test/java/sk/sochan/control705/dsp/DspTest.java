package sk.sochan.control705.dsp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DspTest {

    /** 16 bit LE PCM of a sine. */
    static byte[] sine(double hz, int rate, int samples, double amplitude) {
        byte[] pcm = new byte[samples * 2];
        for (int i = 0; i < samples; i++) {
            short s = (short) Math.round(amplitude * 32767 * Math.sin(2 * Math.PI * hz * i / rate));
            pcm[2 * i] = (byte) s;
            pcm[2 * i + 1] = (byte) (s >> 8);
        }
        return pcm;
    }

    private static float rms(float[] x, int skip) {
        double sum = 0;
        for (int i = skip; i < x.length; i++) {
            sum += x[i] * x[i];
        }
        return (float) Math.sqrt(sum / (x.length - skip));
    }

    @Test
    public void downsamplesKeepingSpeechBand() {
        Resampler r = new Resampler(48000, 16000);
        float[] out = r.process(sine(1000, 48000, 48000, 0.5));
        assertEquals(16000, out.length, 1);
        assertEquals(0.5 / Math.sqrt(2), rms(out, 100), 0.02);
    }

    @Test
    public void removesWhatTheNewRateCannotHold() {
        // 10 kHz would fold back to 6 kHz at 16 kHz
        float[] out = new Resampler(48000, 16000).process(sine(10000, 48000, 48000, 0.5));
        assertTrue("alias " + rms(out, 100), rms(out, 100) < 0.01);
    }

    @Test
    public void upsamples() {
        float[] out = new Resampler(8000, 16000).process(sine(500, 8000, 8000, 0.5));
        assertEquals(16000, out.length, 2);
        assertEquals(0.5 / Math.sqrt(2), rms(out, 100), 0.03);
    }

    @Test
    public void spectrumPeakAtTheTone() {
        float[] x = new float[512];
        for (int i = 0; i < x.length; i++) {
            x[i] = (float) Math.sin(2 * Math.PI * 1000 * i / 16000);
        }
        float[] p = Fft.powerSpectrum(x);
        int best = 0;
        for (int k = 1; k < p.length; k++) {
            if (p[k] > p[best]) {
                best = k;
            }
        }
        assertEquals(32, best); // 1000 Hz / (16000 / 512)
    }
}

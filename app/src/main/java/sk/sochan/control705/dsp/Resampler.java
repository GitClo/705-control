package sk.sochan.control705.dsp;

import java.util.Arrays;

/**
 * Converts a stream of 16 bit PCM to float samples at another rate. Going
 * down, a windowed-sinc low-pass removes what the new rate can't hold
 * first; then linear interpolation picks the new samples. Plain Java.
 */
public final class Resampler {

    private static final int TAPS = 63;

    /** Input samples per output sample. */
    private final double step;
    /** Null when the rate goes up: nothing to remove then. */
    private final float[] lowPass;
    private final float[] history;
    private int historyAt;
    private float previous;
    /** Time of the next output sample, in input samples after "previous". */
    private double next;

    public Resampler(int fromRate, int toRate) {
        step = fromRate / (double) toRate;
        lowPass = fromRate > toRate ? lowPass(0.45 * toRate / fromRate) : null;
        history = new float[TAPS];
    }

    /** 16 bit little-endian samples in, floats in -1..1 out. */
    public float[] process(byte[] pcm) {
        int n = pcm.length / 2;
        float[] out = new float[(int) Math.ceil(n / step) + 1];
        int count = 0;
        for (int i = 0; i < n; i++) {
            float x = (short) ((pcm[2 * i] & 0xff) | (pcm[2 * i + 1] << 8)) / 32768f;
            if (lowPass != null) {
                x = filter(x);
            }
            while (next < 1) {
                out[count++] = previous + (x - previous) * (float) next;
                next += step;
            }
            next -= 1;
            previous = x;
        }
        return count == out.length ? out : Arrays.copyOf(out, count);
    }

    private float filter(float x) {
        history[historyAt] = x;
        historyAt = (historyAt + 1) % TAPS;
        float sum = 0;
        for (int k = 0; k < TAPS; k++) {
            sum += lowPass[k] * history[(historyAt + k) % TAPS];
        }
        return sum;
    }

    /** Hamming-windowed sinc; cutoff as a fraction of the input rate. */
    private static float[] lowPass(double cutoff) {
        float[] h = new float[TAPS];
        int mid = TAPS / 2;
        double sum = 0;
        for (int k = 0; k < TAPS; k++) {
            int m = k - mid;
            double sinc = m == 0 ? 2 * cutoff : Math.sin(2 * Math.PI * cutoff * m) / (Math.PI * m);
            double window = 0.54 - 0.46 * Math.cos(2 * Math.PI * k / (TAPS - 1));
            h[k] = (float) (sinc * window);
            sum += h[k];
        }
        for (int k = 0; k < TAPS; k++) {
            h[k] /= sum;
        }
        return h;
    }
}

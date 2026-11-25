package sk.sochan.control705.vad;

import sk.sochan.control705.dsp.Fft;

/**
 * Classic speech cues, window by window at 16 kHz, next to the model:
 * - pitch: a voice has a periodic part at 70..400 Hz (autocorrelation);
 * - spectral flatness: noise is flat, voiced speech has peaks (formants);
 * - syllable rhythm: speech loudness rises and falls 3..7 times a second.
 * Together they give a 0..1 "sounds like speech" score.
 * Plain Java; not thread-safe.
 */
public final class VoiceFeatures {

    private static final int RATE = SileroVad.SAMPLE_RATE;
    private static final int MIN_LAG = RATE / 400;
    private static final int MAX_LAG = RATE / 70;
    /** The speech band of a radio voice channel. */
    private static final int LOW_HZ = 300;
    private static final int HIGH_HZ = 3400;
    /** Loudness history for the rhythm: 48 windows of 32 ms = 1.5 s. */
    private static final int ENVELOPE = 48;
    private static final float WINDOWS_PER_SECOND = RATE / (float) SileroVad.WINDOW;

    private final float[] envelope = new float[ENVELOPE];
    private int envelopeAt;

    // Last window's results
    public float levelDb;
    public float pitchHz;
    /** Normalized autocorrelation at the pitch lag, 0..1. */
    public float voicing;
    /** 0 = pure tone, 1 = white noise. */
    public float flatness;
    /** Share of loudness modulation at syllable rate, 0..1. */
    public float rhythm;

    /** Scores the window; returns 0..1, higher = more like speech. */
    public float score(float[] w) {
        double energy = 0;
        for (float x : w) {
            energy += x * x;
        }
        float rms = (float) Math.sqrt(energy / w.length);
        levelDb = (float) (20 * Math.log10(rms + 1e-9));
        pitch(w, energy);
        flatness = flatness(Fft.powerSpectrum(w));
        envelope[envelopeAt] = levelDb;
        envelopeAt = (envelopeAt + 1) % ENVELOPE;
        rhythm = rhythm();

        float voiced = clamp((voicing - 0.3f) / 0.4f);
        float peaky = clamp((0.5f - flatness) / 0.4f);
        // A random loudness curve already puts ~0.3 of its power at 3..7 Hz
        float syllables = clamp((rhythm - 0.35f) / 0.3f);
        // Speech needs both: syllables, and a voice in them. A steady
        // carrier is periodic but has no rhythm; noise has neither.
        return syllables * Math.max(voiced, peaky);
    }

    private void pitch(float[] w, double energy) {
        float best = 0;
        int bestLag = 0;
        for (int lag = MIN_LAG; lag <= MAX_LAG; lag++) {
            double sum = 0;
            for (int i = 0; i + lag < w.length; i++) {
                sum += w[i] * w[i + lag];
            }
            // Scaled for the shorter overlap at long lags
            float r = (float) (sum / (energy * (w.length - lag) / w.length + 1e-12));
            if (r > best) {
                best = r;
                bestLag = lag;
            }
        }
        voicing = clamp(best);
        pitchHz = bestLag > 0 ? RATE / (float) bestLag : 0;
    }

    private static float flatness(float[] power) {
        int from = LOW_HZ * (power.length - 1) * 2 / RATE;
        int to = HIGH_HZ * (power.length - 1) * 2 / RATE;
        double logSum = 0;
        double sum = 0;
        for (int k = from; k <= to; k++) {
            double p = power[k] + 1e-12;
            logSum += Math.log(p);
            sum += p;
        }
        int n = to - from + 1;
        return (float) (Math.exp(logSum / n) / (sum / n));
    }

    /** Power of the loudness curve at 3..7 Hz against all of 1..15 Hz. */
    private float rhythm() {
        float mean = 0;
        for (float e : envelope) {
            mean += e;
        }
        mean /= ENVELOPE;
        double syllable = 0;
        double all = 0;
        for (int k = 1; k < ENVELOPE / 2; k++) {
            float hz = k * WINDOWS_PER_SECOND / ENVELOPE;
            if (hz < 1 || hz > 15) {
                continue;
            }
            double re = 0;
            double im = 0;
            for (int i = 0; i < ENVELOPE; i++) {
                double v = envelope[(envelopeAt + i) % ENVELOPE] - mean;
                re += v * Math.cos(2 * Math.PI * k * i / ENVELOPE);
                im -= v * Math.sin(2 * Math.PI * k * i / ENVELOPE);
            }
            double p = re * re + im * im;
            all += p;
            if (hz >= 3 && hz <= 7) {
                syllable += p;
            }
        }
        return all > 0 ? (float) (syllable / all) : 0;
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(1, v));
    }
}

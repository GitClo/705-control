package sk.sochan.control705.vad;

/**
 * Classic speech cues next to the model, window by window at 16 kHz:
 * - voicing: a voice has a periodic part at 70..400 Hz (autocorrelation);
 * - level variation: speech rises and falls by 10..20 dB within a second,
 *   while carriers, tones and squelch noise stay within a dB or two.
 *
 * Chosen on air recordings (2026-11-29, FM through the IC-705): together
 * they marked 53 % of speech windows and none of a carrier, a tone, AFSK
 * packets or open-squelch noise. Spectral flatness (FM noise is shaped by
 * de-emphasis, so it isn't flat) and syllable rhythm did not separate.
 *
 * Plain Java; not thread-safe.
 */
public final class VoiceFeatures {

    private static final int RATE = SileroVad.SAMPLE_RATE;
    private static final int MIN_LAG = RATE / 400;
    private static final int MAX_LAG = RATE / 70;
    /** Loudness history for the variation: 32 windows of 32 ms, about 1 s. */
    private static final int HISTORY = 32;

    private final float[] levels = new float[HISTORY];
    private int levelsAt;
    private int levelsFilled;

    // Last window's results
    public float pitchHz;
    /** Normalized autocorrelation at the pitch lag, 0..1. */
    public float voicing;
    /** Standard deviation of the level over the last second, dB. */
    public float variationDb;

    /** Scores the window; returns 0..1, higher = more like speech. */
    public float score(float[] w) {
        double energy = 0;
        for (float x : w) {
            energy += x * x;
        }
        pitch(w, energy);
        variationDb = variation((float) (10 * Math.log10(energy / w.length + 1e-18)));

        float voiced = clamp((voicing - 0.45f) / 0.3f);
        float varying = clamp((variationDb - 2) / 6);
        // A steady carrier or tone is periodic but doesn't vary; noise is neither
        return voiced * varying;
    }

    /** Forgets the loudness history, e.g. when the squelch closed. */
    public void reset() {
        levelsAt = 0;
        levelsFilled = 0;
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

    private float variation(float levelDb) {
        levels[levelsAt] = levelDb;
        levelsAt = (levelsAt + 1) % HISTORY;
        levelsFilled = Math.min(HISTORY, levelsFilled + 1);
        float mean = 0;
        for (int i = 0; i < levelsFilled; i++) {
            mean += levels[i];
        }
        mean /= levelsFilled;
        float sum = 0;
        for (int i = 0; i < levelsFilled; i++) {
            sum += (levels[i] - mean) * (levels[i] - mean);
        }
        return (float) Math.sqrt(sum / levelsFilled);
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(1, v));
    }
}

package sk.sochan.control705.vad;

import ai.onnxruntime.OrtException;

import sk.sochan.control705.dsp.Resampler;

/**
 * Is someone talking in the receive audio? Cuts the radio's audio into
 * 32 ms windows at 16 kHz and asks the Silero model; the classic cues are
 * worked out alongside for comparison. The decision is the model's, with
 * hysteresis so it doesn't flicker between words. Plain Java; one thread.
 */
public final class VoiceDetector {

    /** What the latest window says. */
    public static final class Result {
        /** False while the radio sends silence (squelch closed). */
        public final boolean audio;
        public final boolean voice;
        /** Model, 0..1 */
        public final float probability;
        /** Classic cues, 0..1 */
        public final float classic;
        public final float levelDb;
        public final float pitchHz;
        public final float voicing;
        public final float flatness;
        public final float rhythm;

        /** A window of silence. */
        Result() {
            this(false, 0, 0, -120, null);
        }

        Result(boolean voice, float probability, float classic, float levelDb, VoiceFeatures f) {
            this.audio = f != null;
            this.voice = voice;
            this.probability = probability;
            this.classic = classic;
            this.levelDb = levelDb;
            this.pitchHz = f != null ? f.pitchHz : 0;
            this.voicing = f != null ? f.voicing : 0;
            this.flatness = f != null ? f.flatness : 0;
            this.rhythm = f != null ? f.rhythm : 0;
        }
    }

    private static final float VOICE_ON = 0.5f;
    private static final float VOICE_OFF = 0.35f;
    /** Pauses between words up to this many windows (~640 ms) keep "voice"; less flickered on air. */
    private static final int HANG_WINDOWS = 20;
    /** Squelch closed: the radio sends exact zeros. Anything real has at least one bit. */
    private static final float SILENT = 0.5f / 32768;


    private final Resampler resampler;
    private final SileroVad model;
    private final VoiceFeatures features = new VoiceFeatures();
    private final float[] window = new float[SileroVad.WINDOW];
    private int filled;
    private boolean voice;
    private int quietWindows;
    private boolean wasSilent = true;

    public VoiceDetector(int inputRate, SileroVad model) {
        this.resampler = new Resampler(inputRate, SileroVad.SAMPLE_RATE);
        this.model = model;
    }

    /** 16 bit PCM as the radio sends it. Returns the newest window's result, or null if none completed. */
    public Result process(byte[] pcm) throws OrtException {
        Result last = null;
        for (float x : resampler.process(pcm)) {
            window[filled++] = x;
            if (filled == window.length) {
                filled = 0;
                last = judge();
            }
        }
        return last;
    }

    private Result judge() throws OrtException {
        float peak = 0;
        for (float x : window) {
            peak = Math.max(peak, Math.abs(x));
        }
        if (peak < SILENT) {
            if (!wasSilent) {
                model.reset(); // the next transmission starts fresh
            }
            wasSilent = true;
            voice = false;
            quietWindows = 0;
            return new Result();
        }
        wasSilent = false;
        // No gain control: the model took the radio's quiet audio (speech at
        // -48 dBFS) best as it is; every gain tried on air made it worse
        float levelDb = level();
        float p = model.probability(window);
        float classic = features.score(window);
        if (p >= VOICE_ON) {
            voice = true;
        }
        // "Quiet" counts only windows in a row clearly below the threshold
        quietWindows = p < VOICE_OFF ? quietWindows + 1 : 0;
        if (quietWindows >= HANG_WINDOWS) {
            voice = false;
        }
        return new Result(voice, p, classic, levelDb, features);
    }

    /** RMS of the window in dBFS. */
    private float level() {
        double sum = 0;
        for (float x : window) {
            sum += x * x;
        }
        return (float) (10 * Math.log10(sum / window.length + 1e-18));
    }
}

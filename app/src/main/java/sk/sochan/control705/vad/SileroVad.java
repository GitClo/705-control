package sk.sochan.control705.vad;

import java.nio.FloatBuffer;
import java.nio.LongBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

/**
 * Silero VAD (v5, MIT): probability that a 32 ms window of 16 kHz audio is
 * speech. The model keeps a recurrent state and wants the last 64 samples
 * of the previous window in front of each new one. Not thread-safe.
 */
public final class SileroVad implements AutoCloseable {

    public static final int SAMPLE_RATE = 16000;
    public static final int WINDOW = 512;
    private static final int CONTEXT = 64;
    private static final long[] STATE_SHAPE = {2, 1, 128};

    private final OrtEnvironment env;
    private final OrtSession session;
    private final float[] input = new float[CONTEXT + WINDOW];
    private final float[] state = new float[2 * 128];

    public SileroVad(byte[] model) throws OrtException {
        env = OrtEnvironment.getEnvironment();
        OrtSession.SessionOptions options = new OrtSession.SessionOptions();
        // Tiny model, one window at a time: more threads only add overhead
        options.setIntraOpNumThreads(1);
        session = env.createSession(model, options);
    }

    /** One window of WINDOW samples in -1..1; returns 0..1. */
    public float probability(float[] window) throws OrtException {
        System.arraycopy(window, 0, input, CONTEXT, WINDOW);
        Map<String, OnnxTensor> in = new HashMap<>();
        try {
            in.put("input", OnnxTensor.createTensor(env, FloatBuffer.wrap(input), new long[]{1, input.length}));
            in.put("state", OnnxTensor.createTensor(env, FloatBuffer.wrap(state), STATE_SHAPE));
            in.put("sr", OnnxTensor.createTensor(env, LongBuffer.wrap(new long[]{SAMPLE_RATE}), new long[0]));
            try (OrtSession.Result out = session.run(in)) {
                float p = ((float[][]) out.get("output").get().getValue())[0][0];
                FloatBuffer next = ((OnnxTensor) out.get("stateN").get()).getFloatBuffer();
                next.get(state);
                System.arraycopy(window, WINDOW - CONTEXT, input, 0, CONTEXT);
                return p;
            }
        } finally {
            for (OnnxTensor t : in.values()) {
                t.close();
            }
        }
    }

    /** Forgets the past, e.g. after silence. */
    public void reset() {
        Arrays.fill(state, 0);
        Arrays.fill(input, 0);
    }

    @Override
    public void close() throws OrtException {
        session.close();
    }
}

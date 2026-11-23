package sk.sochan.control705.radio;

/**
 * Filter width (CI-V 1A 03) is sent as an index. SSB, CW, RTTY: 0..9 =
 * 50..500 Hz in 50 Hz steps, 10..40 = 600..3600 Hz in 100 Hz steps.
 * AM: index n = (n + 1) × 200 Hz.
 */
public final class FilterWidth {

    public static final int MAX_INDEX = 40;
    private static final int MAX_AM_INDEX = 49;

    private FilterWidth() {
    }

    public static int hz(int mode, int index) {
        if (mode == Mode.AM) {
            return (index + 1) * 200;
        }
        return index <= 9 ? (index + 1) * 50 : (index - 4) * 100;
    }

    public static int index(int mode, int hz) {
        if (mode == Mode.AM) {
            return clamp(hz / 200 - 1, MAX_AM_INDEX);
        }
        return clamp(hz <= 500 ? hz / 50 - 1 : hz / 100 + 4, MAX_INDEX);
    }

    private static int clamp(int index, int max) {
        return Math.max(0, Math.min(max, index));
    }
}

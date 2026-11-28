package sk.sochan.control705.ui;

/** Frequency arithmetic for the tuning controls. */
final class Tuning {

    private Tuning() {
    }

    /**
     * n steps from hz. Off the step grid, the first step lands on it, like the
     * radio's own dial.
     */
    static long stepFrom(long hz, int step, int n) {
        if (hz % step == 0) {
            return hz + (long) n * step;
        }
        return n > 0 ? (hz / step + n) * step : (hz / step + n + 1) * step;
    }
}

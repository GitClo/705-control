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

    /** "14.074" or "14,074" = MHz, "7074" = kHz, bigger numbers = Hz. 0 if it isn't a number. */
    static long parseFrequency(String s) {
        try {
            double v = Double.parseDouble(s.trim().replace(',', '.'));
            if (v <= 0) {
                return 0;
            }
            if (v < 1000) {
                return Math.round(v * 1e6);
            }
            if (v < 1000000) {
                return Math.round(v * 1e3);
            }
            return Math.round(v);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}

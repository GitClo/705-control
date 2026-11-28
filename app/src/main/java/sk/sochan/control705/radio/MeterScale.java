package sk.sochan.control705.radio;

/**
 * Raw meter readings (0..255) in real units. Points in between are
 * interpolated. Vd was checked on an IC-705: 114..111 on the BP-272 pack
 * = 7.6..7.4 V.
 */
public final class MeterScale {

    /** S9 is at 120; above that the scale is dB over S9. */
    private static final double[][] S_DB = {{0, -54}, {10, -48}, {30, -36}, {60, -24}, {90, -12},
            {120, 0}, {241, 64}};
    private static final double[][] WATTS = {{0, 0}, {21, 0.5}, {43, 1}, {65, 1.5}, {83, 2}, {95, 2.5}, {105, 3},
            {114, 3.5}, {124, 4}, {143, 5}, {183, 7.5}, {213, 10}, {255, 12}};
    private static final double[][] SWR = {{0, 1}, {48, 1.5}, {80, 2}, {120, 3}, {240, 6}};
    private static final double[][] ALC = {{0, 0}, {120, 1}, {255, 2}};
    private static final double[][] VOLTS = {{0, 0}, {75, 5}, {241, 16}};

    /** Below this the radio runs from its battery pack: at most 5 W instead of 10. */
    public static final double BATTERY_MAX_VOLTS = 10.5;

    private MeterScale() {
    }

    /** dB relative to S9: -54 = S0, 0 = S9, +20 = S9+20. */
    public static double sDbOverS9(int raw) {
        return interpolate(S_DB, raw);
    }

    /** S units 0..9 below S9, as text: "S7", "S9+20". */
    public static String sText(int raw) {
        double db = sDbOverS9(raw);
        if (db <= 0) {
            return "S" + Math.max(0, Math.round(9 + db / 6));
        }
        return "S9+" + Math.round(db);
    }

    public static double watts(int raw) {
        return interpolate(WATTS, raw);
    }

    public static double swr(int raw) {
        return interpolate(SWR, raw);
    }

    /** 0..2, the ALC zone ends at 1. */
    public static double alc(int raw) {
        return interpolate(ALC, raw);
    }

    public static double volts(int raw) {
        return interpolate(VOLTS, raw);
    }

    /**
     * RF power setting (14 0A, 0..255) in watts: 0..100 % of 10 W even on
     * the battery, where the radio still caps the output at 5 W. Measured:
     * 0 % gives 0.1 W.
     */
    public static double rfPowerWatts(int setting, double maxWatts) {
        return Math.min(maxWatts, Math.max(0.1, setting * 10.0 / 255));
    }

    /** Full RF power for the supply the radio runs from. */
    public static double maxWatts(int vdRaw) {
        return vdRaw > 0 && volts(vdRaw) < BATTERY_MAX_VOLTS ? 5 : 10;
    }

    /** The power setting in whole watts for a logbook, -1 before the radio told us both values. */
    public static int logWatts(int setting, int vdRaw) {
        if (setting < 0 || vdRaw <= 0) {
            return -1;
        }
        return (int) Math.round(rfPowerWatts(setting, maxWatts(vdRaw)));
    }

    private static double interpolate(double[][] table, int raw) {
        if (raw <= table[0][0]) {
            return table[0][1];
        }
        for (int i = 1; i < table.length; i++) {
            if (raw <= table[i][0]) {
                double[] a = table[i - 1];
                double[] b = table[i];
                return a[1] + (raw - a[0]) * (b[1] - a[1]) / (b[0] - a[0]);
            }
        }
        return table[table.length - 1][1];
    }
}

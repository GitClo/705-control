package sk.sochan.control705.radio;

/** The 50 CTCSS tones the IC-705 offers, in tenths of a Hz. */
public final class Ctcss {

    public static final int[] TONES = {
            670, 693, 719, 744, 770, 797, 825, 854, 885, 915,
            948, 974, 1000, 1035, 1072, 1109, 1148, 1188, 1230, 1273,
            1318, 1365, 1413, 1462, 1514, 1567, 1598, 1622, 1655, 1679,
            1713, 1738, 1773, 1799, 1835, 1862, 1899, 1928, 1966, 1995,
            2035, 2065, 2107, 2181, 2257, 2291, 2336, 2418, 2503, 2541};

    private Ctcss() {
    }

    /** The index of the tone, or of the nearest one below it. */
    public static int index(int tenths) {
        int i = 0;
        while (i + 1 < TONES.length && TONES[i + 1] <= tenths) {
            i++;
        }
        return i;
    }

    /** "77.0 Hz" */
    public static String name(int tenths) {
        return tenths / 10 + "." + tenths % 10 + " Hz";
    }
}

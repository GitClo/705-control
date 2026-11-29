package sk.sochan.control705.radio;

import java.util.Locale;

/**
 * A position from the radio's own GPS, read with 23 00. Measured on the
 * IC-705 (docs/PROTOCOL.md): after 23 00 come latitude (degrees, minutes
 * with four decimals, 01 = north), longitude (two bytes of degrees, the
 * same minutes, 01 = east), then altitude, course, speed and the UTC date
 * and time, which the app doesn't use. Plain Java, immutable.
 */
public final class GpsPosition {

    /** Degrees, north and east positive. */
    public final double latitude;
    public final double longitude;

    GpsPosition(double latitude, double longitude) {
        this.latitude = latitude;
        this.longitude = longitude;
    }

    /**
     * From the data after 23 00; null without a position: the radio sends
     * a single FF with its GPS switched off, zeros are taken as no fix.
     */
    public static GpsPosition parse(byte[] b, int off, int length) {
        if (length < 11) {
            return null;
        }
        double lat = digits(b, off, 1) + minutes(b, off + 1);
        double lon = digits(b, off + 5, 2) + minutes(b, off + 7);
        if (lat == 0 && lon == 0) {
            return null;
        }
        return new GpsPosition(b[off + 4] == 0x01 ? lat : -lat, b[off + 10] == 0x01 ? lon : -lon);
    }

    /**
     * Maidenhead locator, six characters (e.g. JO70fc): about 5 x 2.5 km,
     * what logbooks and contests use.
     */
    public String locator() {
        double lon = longitude + 180;
        double lat = latitude + 90;
        char[] c = new char[6];
        c[0] = (char) ('A' + (int) (lon / 20));
        c[1] = (char) ('A' + (int) (lat / 10));
        c[2] = (char) ('0' + (int) (lon % 20 / 2));
        c[3] = (char) ('0' + (int) (lat % 10));
        c[4] = (char) ('a' + (int) (lon % 2 * 12));
        c[5] = (char) ('a' + (int) (lat % 1 * 24));
        return new String(c);
    }

    @Override
    public String toString() {
        return String.format(Locale.US, "%.4f %.4f", latitude, longitude);
    }

    /** "MM mm mm" = MM.mmmm minutes, as degrees. */
    private static double minutes(byte[] b, int off) {
        return digits(b, off, 3) / 10000.0 / 60;
    }

    /** BCD bytes as one number, most significant first. */
    private static long digits(byte[] b, int off, int bytes) {
        long v = 0;
        for (int i = 0; i < bytes; i++) {
            v = v * 100 + (b[off + i] >> 4 & 0x0f) * 10 + (b[off + i] & 0x0f);
        }
        return v;
    }
}

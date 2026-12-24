package sk.sochan.control705.civ;

/** The BCD encodings CI-V uses (docs/PROTOCOL.md 2). */
public final class Bcd {

    private Bcd() {
    }

    /** Two digits per byte, least significant byte first: frequencies, scope span. */
    public static byte[] encodeLE(long value, int bytes) {
        byte[] out = new byte[bytes];
        long v = Math.max(0, value);
        for (int i = 0; i < bytes; i++) {
            int low = (int) (v % 10);
            v /= 10;
            int high = (int) (v % 10);
            v /= 10;
            out[i] = (byte) (high << 4 | low);
        }
        return out;
    }

    public static long decodeLE(byte[] b, int off, int bytes) {
        long value = 0;
        long factor = 1;
        for (int i = 0; i < bytes; i++) {
            int x = b[off + i] & 0xff;
            value += (x & 0x0f) * factor;
            factor *= 10;
            value += (x >> 4) * factor;
            factor *= 10;
        }
        return value;
    }

    /** Two digits per byte, most significant byte first: tone frequencies (00 07 70 = 77.0 Hz). */
    public static byte[] encodeBE(long value, int bytes) {
        byte[] le = encodeLE(value, bytes);
        byte[] out = new byte[bytes];
        for (int i = 0; i < bytes; i++) {
            out[i] = le[bytes - 1 - i];
        }
        return out;
    }

    public static long decodeBE(byte[] b, int off, int bytes) {
        long value = 0;
        for (int i = 0; i < bytes; i++) {
            int x = b[off + i] & 0xff;
            value = value * 100 + (x >> 4) * 10 + (x & 0x0f);
        }
        return value;
    }

    /** A level 0..255 as four digits in two bytes: 255 → 02 55. */
    public static byte[] encodeLevel(int value) {
        int v = Math.max(0, Math.min(255, value));
        return new byte[]{(byte) (v / 100), (byte) ((v / 10 % 10) << 4 | v % 10)};
    }

    public static int decodeLevel(byte[] b, int off) {
        return decodeByte(b[off] & 0xff) * 100 + decodeByte(b[off + 1] & 0xff);
    }

    /** One byte, two digits, 0..99. */
    public static int encodeByte(int value) {
        int v = Math.max(0, Math.min(99, value));
        return (v / 10) << 4 | v % 10;
    }

    public static int decodeByte(int b) {
        return (b >> 4 & 0x0f) * 10 + (b & 0x0f);
    }
}

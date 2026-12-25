package sk.sochan.control705.civ;

/** Bytes as "fe fe a4 e0" and back. */
public final class Hex {

    private static final char[] DIGITS = "0123456789abcdef".toCharArray();

    private Hex() {
    }

    public static String of(byte[] b) {
        return of(b, 0, b.length);
    }

    public static String of(byte[] b, int off, int count) {
        StringBuilder sb = new StringBuilder(count * 3);
        for (int i = off; i < off + count && i < b.length; i++) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(DIGITS[(b[i] >> 4) & 0x0f]).append(DIGITS[b[i] & 0x0f]);
        }
        return sb.toString();
    }

    /** "1c 01", "1C01" or "fe fe a4 e0 1c 01 fd"; anything but hex digits is ignored. */
    public static byte[] parse(String s) {
        String digits = s.replaceAll("[^0-9a-fA-F]", "");
        if (digits.length() % 2 != 0) {
            throw new IllegalArgumentException("odd number of hex digits");
        }
        byte[] out = new byte[digits.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(digits.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }

    /** Small helper for building bodies from int literals. */
    public static byte[] bytes(int... values) {
        byte[] out = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            out[i] = (byte) values[i];
        }
        return out;
    }

    public static byte[] concat(byte[]... parts) {
        int length = 0;
        for (byte[] p : parts) {
            length += p.length;
        }
        byte[] out = new byte[length];
        int at = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, out, at, p.length);
            at += p.length;
        }
        return out;
    }
}

package sk.sochan.control705.lan;

import java.nio.charset.StandardCharsets;

/**
 * Reading and writing packet fields in a byte array. Little-endian unless
 * the name says BE.
 */
final class Wire {

    private Wire() {
    }

    static int u8(byte[] p, int off) {
        return p[off] & 0xff;
    }

    static int u16(byte[] p, int off) {
        return (p[off] & 0xff) | (p[off + 1] & 0xff) << 8;
    }

    static int u32(byte[] p, int off) {
        return u16(p, off) | u16(p, off + 2) << 16;
    }

    static int u16be(byte[] p, int off) {
        return (p[off] & 0xff) << 8 | (p[off + 1] & 0xff);
    }

    static void put16(byte[] p, int off, int value) {
        p[off] = (byte) value;
        p[off + 1] = (byte) (value >> 8);
    }

    static void put32(byte[] p, int off, int value) {
        put16(p, off, value);
        put16(p, off + 2, value >> 16);
    }

    static void put16be(byte[] p, int off, int value) {
        p[off] = (byte) (value >> 8);
        p[off + 1] = (byte) value;
    }

    static void put32be(byte[] p, int off, int value) {
        put16be(p, off, value >> 16);
        put16be(p, off + 2, value);
    }

    /** Zero-terminated text in a fixed size field. */
    static String text(byte[] p, int off, int size) {
        int end = off;
        while (end < off + size && end < p.length && p[end] != 0) {
            end++;
        }
        return new String(p, off, end - off, StandardCharsets.US_ASCII);
    }

    static void putText(byte[] p, int off, int size, String s) {
        byte[] b = s.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(b, 0, p, off, Math.min(b.length, size));
    }
}

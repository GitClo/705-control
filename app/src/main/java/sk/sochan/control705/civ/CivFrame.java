package sk.sochan.control705.civ;

/**
 * One CI-V frame: {@code FE FE <to> <from> <command> [sub] [data…] FD}.
 * "Body" is everything between the addresses and FD, starting with the
 * command byte.
 */
public final class CivFrame {

    public static final int PREAMBLE = 0xfe;
    public static final int END = 0xfd;
    public static final int OK = 0xfb;
    public static final int NG = 0xfa;
    /** Our address as a controller. */
    public static final int CONTROLLER = 0xe0;
    /** "To" of transceive broadcasts. */
    public static final int BROADCAST = 0x00;

    private static final int BODY = 4;

    private final byte[] bytes;

    private CivFrame(byte[] bytes) {
        this.bytes = bytes;
    }

    /** null if it isn't a complete frame. */
    public static CivFrame parse(byte[] bytes) {
        if (bytes.length < BODY + 2 || (bytes[0] & 0xff) != PREAMBLE || (bytes[1] & 0xff) != PREAMBLE
                || (bytes[bytes.length - 1] & 0xff) != END) {
            return null;
        }
        return new CivFrame(bytes);
    }

    public static byte[] build(int to, byte[] body) {
        byte[] f = new byte[body.length + BODY + 1];
        f[0] = (byte) PREAMBLE;
        f[1] = (byte) PREAMBLE;
        f[2] = (byte) to;
        f[3] = (byte) CONTROLLER;
        System.arraycopy(body, 0, f, BODY, body.length);
        f[f.length - 1] = (byte) END;
        return f;
    }

    public byte[] bytes() {
        return bytes;
    }

    public int to() {
        return bytes[2] & 0xff;
    }

    public int from() {
        return bytes[3] & 0xff;
    }

    public int command() {
        return bytes[BODY] & 0xff;
    }

    /** Byte after the command, -1 if there is none. */
    public int sub() {
        return bodyLength() > 1 ? at(1) : -1;
    }

    /** Length of the body, command byte included. */
    public int bodyLength() {
        return bytes.length - BODY - 1;
    }

    /** Body byte i as 0..255; 0 is the command. */
    public int at(int i) {
        return bytes[BODY + i] & 0xff;
    }

    /** Offset in bytes() of body byte i, for the BCD decoders. */
    public int offset(int i) {
        return BODY + i;
    }

    /** One of our own frames: the IC-705 sends everything back. */
    public boolean isEcho() {
        return from() == CONTROLLER;
    }

    public boolean isOk() {
        return command() == OK;
    }

    public boolean isNg() {
        return command() == NG;
    }

    public boolean isBroadcast() {
        return to() == BROADCAST;
    }

    @Override
    public String toString() {
        return Hex.of(bytes);
    }
}

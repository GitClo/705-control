package sk.sochan.control705.radio;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

import sk.sochan.control705.civ.Bcd;
import sk.sochan.control705.civ.Hex;

/**
 * One memory or call channel, as 1A 00 reads and writes it. Measured on the
 * IC-705 (docs/PROTOCOL.md 2.2): after group and channel come a select
 * byte, frequency, mode, filter, data mode, duplex and tone, digital
 * squelch, tone, TSQL tone, DTCS, DV squelch code, duplex offset and the
 * three D-STAR callsigns; then the same again without the select byte
 * (used for transmit with split on), then a 16 character name. An empty
 * channel answers FF after its number. Plain Java, immutable.
 */
public final class MemoryChannel {

    /** The group of the four call channels (144 C1, C2, 430 C1, C2). */
    public static final int CALL_GROUP = 100;
    public static final int NAME_LENGTH = 16;

    /** One set of settings: 47 bytes, the record has it twice. */
    private static final int SETTINGS = 47;
    private static final int RECORD = 1 + SETTINGS * 2 + NAME_LENGTH;

    public final int group;
    public final int channel;
    public final long hz;
    public final int mode;
    public final int filter;
    public final boolean data;
    /** 0 simplex, 1 DUP−, 2 DUP+ */
    public final int duplex;
    /** 0 off, 1 TONE, 2 TSQL; higher: DTCS variants */
    public final int toneMode;
    /** Tenths of a Hz */
    public final int tone;
    public final int tsqlTone;
    public final long offsetHz;
    public final String name;

    public MemoryChannel(int group, int channel, long hz, int mode, int filter, boolean data, int duplex,
                         int toneMode, int tone, int tsqlTone, long offsetHz, String name) {
        this.group = group;
        this.channel = channel;
        this.hz = hz;
        this.mode = mode;
        this.filter = filter;
        this.data = data;
        this.duplex = duplex;
        this.toneMode = toneMode;
        this.tone = tone;
        this.tsqlTone = tsqlTone;
        this.offsetHz = offsetHz;
        this.name = name;
    }

    /** 1A 00 gg gg cc cc: reads one channel. */
    public static byte[] readCommand(int group, int channel) {
        return Hex.concat(Hex.bytes(Commands.SETTINGS, Commands.MEMORY), address(group, channel));
    }

    /** Empties a channel (not possible for call channels). */
    public static byte[] clearCommand(int group, int channel) {
        return Hex.concat(readCommand(group, channel), Hex.bytes(0xff));
    }

    /**
     * From the body of a 1A 00 answer (from 1A on); null for an empty
     * channel or something too short to be a record.
     */
    public static MemoryChannel parse(byte[] b, int off, int length) {
        if (length < 6 + RECORD) {
            return null;
        }
        int group = (int) Bcd.decodeBE(b, off + 2, 2);
        int channel = (int) Bcd.decodeBE(b, off + 4, 2);
        int p = off + 7; // after the select byte
        String name = new String(b, off + 6 + 1 + SETTINGS * 2, NAME_LENGTH, StandardCharsets.US_ASCII).trim();
        return new MemoryChannel(group, channel,
                Bcd.decodeLE(b, p, 5),
                b[p + 5] & 0xff,
                b[p + 6] & 0xff,
                (b[p + 7] & 0x0f) != 0,
                (b[p + 8] & 0xf0) >> 4,
                b[p + 8] & 0x0f,
                (int) Bcd.decodeBE(b, p + 10, 3),
                (int) Bcd.decodeBE(b, p + 13, 3),
                Bcd.decodeLE(b, p + 20, 3) * 100,
                name);
    }

    /** The 1A 00 command that stores this channel. */
    public byte[] writeCommand() {
        byte[] settings = settings();
        byte[] name16 = new byte[NAME_LENGTH];
        Arrays.fill(name16, (byte) ' ');
        byte[] n = cleanName(name).getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(n, 0, name16, 0, n.length);
        // Select byte 00: not in a memory scan group
        return Hex.concat(readCommand(group, channel), Hex.bytes(0x00), settings, settings, name16);
    }

    /** What the radio can store: printable ASCII, at most 16 characters. */
    public static String cleanName(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length() && out.length() < NAME_LENGTH; i++) {
            char c = s.charAt(i);
            out.append(c >= ' ' && c <= '~' ? c : '?');
        }
        return out.toString().trim();
    }

    private byte[] settings() {
        return Hex.concat(
                Bcd.encodeLE(hz, 5),
                Hex.bytes(mode, filter, data ? 0x01 : 0x00, duplex << 4 | toneMode, 0x00),
                Bcd.encodeBE(tone, 3),
                Bcd.encodeBE(tsqlTone, 3),
                Hex.bytes(0x00, 0x00, 0x23, 0x00), // DTCS 023 normal, DV squelch code 0: the radio's defaults
                Bcd.encodeLE(offsetHz / 100, 3),
                // D-STAR UR, R1, R2 as on an untouched channel
                "CQCQCQ  ".getBytes(StandardCharsets.US_ASCII),
                "                ".getBytes(StandardCharsets.US_ASCII));
    }

    private static byte[] address(int group, int channel) {
        return Hex.concat(Bcd.encodeBE(group, 2), Bcd.encodeBE(channel, 2));
    }

    /** "07", or "C1"/"C2" for the call channels. */
    public String number() {
        if (group == CALL_GROUP) {
            return (channel < 2 ? "144 C" : "430 C") + (channel % 2 + 1);
        }
        return String.format(Locale.US, "%02d", channel);
    }
}

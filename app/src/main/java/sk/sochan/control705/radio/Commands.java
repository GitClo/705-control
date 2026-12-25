package sk.sochan.control705.radio;

import sk.sochan.control705.civ.Bcd;
import sk.sochan.control705.civ.Hex;

/**
 * IC-705 CI-V command bodies (command byte first, without addresses).
 * See the command table in docs/PROTOCOL.md 2.1.
 */
public final class Commands {

    // Command bytes
    public static final int FREQUENCY_BROADCAST = 0x00;
    public static final int MODE_BROADCAST = 0x01;
    public static final int READ_FREQUENCY = 0x03;
    public static final int READ_MODE = 0x04;
    public static final int SET_FREQUENCY = 0x05;
    public static final int SET_MODE = 0x06;
    public static final int VFO = 0x07;
    /** Alone: memory channel mode (07 alone: VFO mode). */
    public static final int MEMORY_MODE = 0x08;
    /** Duplex offset: 0C reads, 0D sets; 3 bytes BCD in 100 Hz, least significant first. */
    public static final int READ_DUPLEX_OFFSET = 0x0c;
    public static final int SET_DUPLEX_OFFSET = 0x0d;
    public static final int SPLIT = 0x0f;
    public static final int ATTENUATOR = 0x11;
    public static final int LEVEL = 0x14;
    public static final int METER = 0x15;
    public static final int FUNCTION = 0x16;
    public static final int CW_TEXT = 0x17;
    public static final int POWER = 0x18;
    public static final int TRANSCEIVER_ID = 0x19;
    public static final int SETTINGS = 0x1a;
    public static final int TONE = 0x1b;
    public static final int TX = 0x1c;
    public static final int RIT = 0x21;
    public static final int GPS = 0x23;
    public static final int VFO_FREQUENCY = 0x25;
    public static final int VFO_MODE = 0x26;
    public static final int SCOPE = 0x27;

    // Sub commands of SETTINGS (1A)
    public static final int MEMORY = 0x00;
    public static final int BAND_STACK = 0x01;
    public static final int FILTER_WIDTH = 0x03;
    public static final int DATA_MODE = 0x06;

    // Sub commands of TONE (1B): 3 bytes BCD in tenths of a Hz, most significant first
    public static final int REPEATER_TONE = 0x00;
    public static final int TSQL_TONE = 0x01;

    // Sub commands of GPS (23)
    public static final int GPS_POSITION = 0x00;

    // Sub commands of TX (1C)
    public static final int PTT = 0x00;
    public static final int TUNER = 0x01;

    // Sub commands of METER (15)
    public static final int SQUELCH_OPEN = 0x01;
    public static final int S_METER = 0x02;
    public static final int OVERFLOW = 0x07;
    public static final int PO = 0x11;
    public static final int SWR = 0x12;
    public static final int ALC = 0x13;
    public static final int COMP = 0x14;
    public static final int VD = 0x15;
    public static final int ID = 0x16;

    // Sub commands of SCOPE (27); the settings take 00 (main receiver) after them
    public static final int SCOPE_DATA = 0x00;
    public static final int SCOPE_ON = 0x10;
    public static final int SCOPE_OUTPUT = 0x11;
    public static final int SCOPE_MODE = 0x14;
    public static final int SCOPE_SPAN = 0x15;
    public static final int SCOPE_HOLD = 0x17;
    public static final int SCOPE_REF = 0x19;
    public static final int SCOPE_SPEED = 0x1a;

    /** Frequencies the radio tunes to. */
    public static final long MIN_HZ = 30000;
    public static final long MAX_HZ = 470000000;

    /** The most characters one CW text command takes. */
    public static final int CW_TEXT_MAX = 30;

    private Commands() {
    }

    // ------------------------------------------------------------------
    // Reads

    /** Frequency of the selected (other = false) or unselected VFO. */
    public static byte[] readFrequency(boolean other) {
        return Hex.bytes(VFO_FREQUENCY, other ? 0x01 : 0x00);
    }

    public static byte[] readMode() {
        return Hex.bytes(READ_MODE);
    }

    public static byte[] read(int command) {
        return Hex.bytes(command);
    }

    public static byte[] read(int command, int sub) {
        return Hex.bytes(command, sub);
    }

    public static byte[] readLevel(Level level) {
        return Hex.bytes(LEVEL, level.sub);
    }

    public static byte[] readFunction(Function function) {
        return Hex.bytes(FUNCTION, function.sub);
    }

    public static byte[] readMeter(int meter) {
        return Hex.bytes(METER, meter);
    }

    public static byte[] readScope(int setting) {
        return setting == SCOPE_ON || setting == SCOPE_OUTPUT
                ? Hex.bytes(SCOPE, setting) : Hex.bytes(SCOPE, setting, 0x00);
    }

    // ------------------------------------------------------------------
    // Settings

    public static byte[] setFrequency(long hz) {
        return Hex.concat(Hex.bytes(SET_FREQUENCY), Bcd.encodeLE(hz, 5));
    }

    public static byte[] setMode(int mode, int filter) {
        return Hex.bytes(SET_MODE, mode, filter);
    }

    public static byte[] setDataMode(boolean on, int filter) {
        return Hex.bytes(SETTINGS, DATA_MODE, on ? 0x01 : 0x00, on ? filter : 0x00);
    }

    public static byte[] setFilterWidth(int index) {
        return Hex.bytes(SETTINGS, FILTER_WIDTH, Bcd.encodeByte(index));
    }

    public static byte[] setLevel(Level level, int value) {
        return Hex.concat(Hex.bytes(LEVEL, level.sub), Bcd.encodeLevel(value));
    }

    public static byte[] setFunction(Function function, int value) {
        return Hex.bytes(FUNCTION, function.sub, value);
    }

    public static byte[] setAttenuator(boolean on) {
        return Hex.bytes(ATTENUATOR, on ? 0x20 : 0x00);
    }

    public static byte[] setSplit(boolean on) {
        return Hex.bytes(SPLIT, on ? 0x01 : 0x00);
    }

    /** 0 simplex, 1 DUP−, 2 DUP+ */
    public static byte[] setDuplex(int duplex) {
        return Hex.bytes(SPLIT, 0x10 + duplex);
    }

    public static byte[] setDuplexOffset(long hz) {
        return Hex.concat(Hex.bytes(SET_DUPLEX_OFFSET), Bcd.encodeLE(hz / 100, 3));
    }

    /** sub REPEATER_TONE or TSQL_TONE; tenths of a Hz, 770 = 77.0 Hz. */
    public static byte[] setTone(int sub, int tenths) {
        return Hex.concat(Hex.bytes(TONE, sub), Bcd.encodeBE(tenths, 3));
    }

    /** 08 A0 gg gg; group 0100 holds the call channels. */
    public static byte[] selectMemoryGroup(int group) {
        return Hex.concat(Hex.bytes(MEMORY_MODE, 0xa0), Bcd.encodeBE(group, 2));
    }

    /** 08 cc cc: memory mode on this channel of the selected group. */
    public static byte[] selectMemoryChannel(int channel) {
        return Hex.concat(Hex.bytes(MEMORY_MODE), Bcd.encodeBE(channel, 2));
    }

    public static byte[] selectVfo(boolean b) {
        return Hex.bytes(VFO, b ? 0x01 : 0x00);
    }

    public static byte[] swapVfo() {
        return Hex.bytes(VFO, 0xb0);
    }

    public static byte[] equalizeVfo() {
        return Hex.bytes(VFO, 0xa0);
    }

    public static byte[] ptt(boolean on) {
        return Hex.bytes(TX, PTT, on ? 0x01 : 0x00);
    }

    /** 0 off, 1 on, 2 start tuning */
    public static byte[] tuner(int value) {
        return Hex.bytes(TX, TUNER, value);
    }

    public static byte[] power(boolean on) {
        return Hex.bytes(POWER, on ? 0x01 : 0x00);
    }

    /** Recalls the band's last used frequency and mode, like the band key. */
    public static byte[] recallBand(int register) {
        return Hex.bytes(SETTINGS, BAND_STACK, Bcd.encodeByte(register), 0x01);
    }

    /** Up to CW_TEXT_MAX characters for the radio's keyer. */
    public static byte[] cwText(String text) {
        byte[] b = new byte[text.length() + 1];
        b[0] = CW_TEXT;
        for (int i = 0; i < text.length(); i++) {
            b[i + 1] = (byte) text.charAt(i);
        }
        return b;
    }

    public static byte[] stopCw() {
        return Hex.bytes(CW_TEXT, 0xff);
    }

    public static byte[] setScope(int setting, boolean on) {
        return setting == SCOPE_ON || setting == SCOPE_OUTPUT
                ? Hex.bytes(SCOPE, setting, on ? 0x01 : 0x00) : Hex.bytes(SCOPE, setting, 0x00, on ? 0x01 : 0x00);
    }

    /** 0 center, 1 fixed, 2 scroll-C, 3 scroll-F; or 0 fast, 1 mid, 2 slow for the speed */
    public static byte[] setScopeValue(int setting, int value) {
        return Hex.bytes(SCOPE, setting, 0x00, value);
    }

    /** ± half span, Hz. */
    public static byte[] setScopeSpan(int halfSpanHz) {
        return Hex.concat(Hex.bytes(SCOPE, SCOPE_SPAN, 0x00), Bcd.encodeLE(halfSpanHz, 5));
    }

    /** Reference level in tenths of a dB, -200..200. */
    public static byte[] setScopeRef(int tenths) {
        int magnitude = Math.abs(tenths);
        return Hex.bytes(SCOPE, SCOPE_REF, 0x00, Bcd.encodeByte(magnitude / 10), (magnitude % 10) << 4,
                tenths < 0 ? 0x01 : 0x00);
    }
}

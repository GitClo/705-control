package sk.sochan.control705.lan;

import java.util.Arrays;

/** One radio from the capabilities packet (docs/PROTOCOL.md 1.5). */
final class RadioInfo {

    /** The whole record: the stream request quotes part of it back. */
    final byte[] record;
    final String name;
    final String audioName;
    final int civAddress;
    /** The radio takes TX audio over the network. */
    final boolean txAudio;

    private RadioInfo(byte[] record) {
        this.record = record;
        this.name = Wire.text(record, 0x10, 32);
        this.audioName = Wire.text(record, 0x30, 32);
        this.civAddress = Wire.u8(record, 0x52);
        this.txAudio = Wire.u16(record, 0x55) > 1;
    }

    static boolean isCapabilities(byte[] p) {
        return p.length > Packets.CAPABILITIES_SIZE
                && (p.length - Packets.CAPABILITIES_SIZE) % Packets.RADIO_RECORD_SIZE == 0;
    }

    /** The first radio in a capabilities packet. */
    static RadioInfo first(byte[] capabilities) {
        int from = Packets.CAPABILITIES_SIZE;
        return new RadioInfo(Arrays.copyOfRange(capabilities, from, from + Packets.RADIO_RECORD_SIZE));
    }

    static int count(byte[] capabilities) {
        return Wire.u16be(capabilities, 0x40);
    }

    /** Radios identified by MAC address rather than a GUID. */
    boolean usesMac() {
        return Wire.u16(record, 0x07) == 0x8010;
    }
}

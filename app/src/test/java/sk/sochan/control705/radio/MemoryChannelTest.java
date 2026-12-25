package sk.sochan.control705.radio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import sk.sochan.control705.civ.CivFrame;
import sk.sochan.control705.civ.Hex;

/** Records as the IC-705 sent and took them (2026-12-24). */
public class MemoryChannelTest {

    private static final String CALL_C1 = "fe fe e0 a4 1a 00 01 00 00 00 00 00 00 50 45 01 05 01 00 00 00 00 08 85"
            + " 00 08 85 00 00 23 00 00 00 00 43 51 43 51 43 51 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20"
            + " 20 20 00 00 50 45 01 05 01 00 00 00 00 08 85 00 08 85 00 00 23 00 00 00 00 43 51 43 51 43 51 20"
            + " 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 46 4d 20 43 61 6c 6c 20 43 48 20 20 20 20 20"
            + " 20 fd";

    /** Written to channel 99, read back the same: DUP−, TONE 77.0 Hz, offset 7.6 MHz. */
    private static final String WRITTEN = "1a 00 00 00 00 99 00 00 00 50 45 01 05 01 00 11 00 00 07 70 00 07 70"
            + " 00 00 23 00 00 60 07 43 51 43 51 43 51 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00"
            + " 00 50 45 01 05 01 00 11 00 00 07 70 00 07 70 00 00 23 00 00 60 07 43 51 43 51 43 51 20 20 20 20"
            + " 20 20 20 20 20 20 20 20 20 20 20 20 20 20 54 45 53 54 20 37 30 35 43 54 52 4c 20 20 20 20";

    private static MemoryChannel parse(String hex) {
        CivFrame f = CivFrame.parse(Hex.parse(hex));
        return MemoryChannel.parse(f.bytes(), f.offset(0), f.bodyLength());
    }

    @Test
    public void callChannel() {
        MemoryChannel m = parse(CALL_C1);
        assertEquals(MemoryChannel.CALL_GROUP, m.group);
        assertEquals(0, m.channel);
        assertEquals("144 C1", m.number());
        assertEquals(145500000L, m.hz);
        assertEquals(Mode.FM, m.mode);
        assertEquals(0, m.duplex);
        assertEquals(885, m.tone);
        assertEquals("FM Call CH", m.name);
    }

    @Test
    public void emptyChannel() {
        assertNull(parse("fe fe e0 a4 1a 00 00 00 00 99 ff fd"));
    }

    @Test
    public void writesWhatTheRadioTook() {
        MemoryChannel m = new MemoryChannel(0, 99, 145500000L, Mode.FM, 1, false, 1, 1, 770, 770, 7600000L,
                "TEST 705CTRL");
        assertEquals(WRITTEN, Hex.of(m.writeCommand()));
        MemoryChannel back = parse("fe fe e0 a4 " + WRITTEN + " fd");
        assertEquals(1, back.duplex);
        assertEquals(1, back.toneMode);
        assertEquals(7600000L, back.offsetHz);
        assertEquals("99", back.number());
    }

    @Test
    public void clearAndNames() {
        assertEquals("1a 00 00 00 00 99 ff", Hex.of(MemoryChannel.clearCommand(0, 99)));
        assertEquals("Bratislava ?", MemoryChannel.cleanName("Bratislava č"));
        assertEquals(16, MemoryChannel.cleanName("A very long repeater name").length());
    }
}

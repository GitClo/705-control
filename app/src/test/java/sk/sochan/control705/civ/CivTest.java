package sk.sochan.control705.civ;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

public class CivTest {

    @Test
    public void frequencyBcd() {
        assertArrayEquals(Hex.parse("00 40 07 14 00"), Bcd.encodeLE(14074000, 5));
        assertEquals(432600000L, Bcd.decodeLE(Hex.parse("00 00 60 32 04"), 0, 5));
    }

    @Test
    public void levelBcd() {
        assertArrayEquals(Hex.parse("02 55"), Bcd.encodeLevel(255));
        assertArrayEquals(Hex.parse("00 00"), Bcd.encodeLevel(-5));
        assertEquals(16, Bcd.decodeLevel(Hex.parse("00 16"), 0));
        assertEquals(114, Bcd.decodeLevel(Hex.parse("01 14"), 0));
    }

    @Test
    public void framesSplitAcrossPackets() {
        FrameSplitter splitter = new FrameSplitter();
        assertTrue(splitter.feed(Hex.parse("fe fe e0 a4 15 11")).isEmpty());
        List<CivFrame> frames = splitter.feed(Hex.parse("00 16 fd fe fe a4 e0 25 00 fd 77"));
        assertEquals(2, frames.size());
        CivFrame po = frames.get(0);
        assertEquals(0x15, po.command());
        assertEquals(0x11, po.sub());
        assertEquals(16, Bcd.decodeLevel(po.bytes(), po.offset(2)));
        assertFalse(po.isEcho());
        assertTrue(frames.get(1).isEcho());
    }

    @Test
    public void okAndNg() {
        assertTrue(CivFrame.parse(Hex.parse("fe fe e0 a4 fb fd")).isOk());
        assertTrue(CivFrame.parse(Hex.parse("fe fe e0 a4 fa fd")).isNg());
        assertEquals(-1, CivFrame.parse(Hex.parse("fe fe e0 a4 fb fd")).sub());
        assertNull(CivFrame.parse(Hex.parse("fe e0 a4 fb fd")));
    }

    @Test
    public void buildFrame() {
        assertEquals("fe fe a4 e0 1c 00 01 fd", Hex.of(CivFrame.build(0xa4, Hex.parse("1c 00 01"))));
    }
}

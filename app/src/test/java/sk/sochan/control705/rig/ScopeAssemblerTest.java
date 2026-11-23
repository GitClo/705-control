package sk.sochan.control705.rig;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import sk.sochan.control705.civ.CivFrame;
import sk.sochan.control705.civ.Hex;

public class ScopeAssemblerTest {

    private byte[] pixels;
    private long start;
    private long end;
    private boolean outOfRange;

    private final ScopeAssembler assembler = new ScopeAssembler(new ScopeAssembler.Listener() {
        @Override
        public void onSweep(byte[] p, long startHz, long endHz, int mode, boolean oor) {
            pixels = p;
            start = startHz;
            end = endHz;
            outOfRange = oor;
        }
    });

    @Test
    public void lanSweepInOneFrame() {
        // Center mode, 432.600 MHz ± 5 kHz, then three pixels
        assembler.feed(CivFrame.parse(Hex.parse(
                "fe fe e0 a4 27 00 00 01 01 00 00 00 60 32 04 00 50 00 00 00 00 10 20 30 fd")));
        assertEquals(3, pixels.length);
        assertEquals(432595000L, start);
        assertEquals(432605000L, end);
    }

    @Test
    public void usbSweepInParts() {
        assembler.feed(CivFrame.parse(Hex.parse("fe fe e0 a4 27 00 00 01 03 01 00 00 00 14 00 00 00 10 14 00 00 fd")));
        assembler.feed(CivFrame.parse(Hex.parse("fe fe e0 a4 27 00 00 02 03 01 02 fd")));
        assertEquals(null, pixels);
        assembler.feed(CivFrame.parse(Hex.parse("fe fe e0 a4 27 00 00 03 03 03 fd")));
        assertEquals(3, pixels.length);
        assertEquals(14000000L, start);
        assertEquals(14100000L, end);
    }

    @Test
    public void outOfRange() {
        assembler.feed(CivFrame.parse(Hex.parse("fe fe e0 a4 27 00 00 01 01 01 00 00 00 14 00 00 00 10 14 00 01 fd")));
        assertTrue(outOfRange);
        assertEquals(0, pixels.length);
    }
}

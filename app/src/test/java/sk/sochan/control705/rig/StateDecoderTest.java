package sk.sochan.control705.rig;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import sk.sochan.control705.civ.CivFrame;
import sk.sochan.control705.civ.Hex;
import sk.sochan.control705.radio.Function;
import sk.sochan.control705.radio.Level;
import sk.sochan.control705.radio.Mode;

/** Frames as the IC-705 sent them in the radio test logs. */
public class StateDecoderTest {

    private final RigState state = new RigState();
    private String recentKey = "";

    private final StateDecoder.Recent recent = new StateDecoder.Recent() {
        @Override
        public boolean recentlySet(String key) {
            return key.equals(recentKey);
        }
    };

    private void apply(String hex) {
        assertTrue(hex, StateDecoder.apply(CivFrame.parse(Hex.parse(hex)), state, recent));
    }

    @Test
    public void vfo() {
        apply("fe fe e0 a4 25 00 00 00 40 45 04 fd");
        apply("fe fe e0 a4 25 01 00 50 42 45 04 fd");
        apply("fe fe e0 a4 04 05 01 fd");
        assertEquals(445400000L, state.frequency);
        assertEquals(445425000L, state.otherFrequency);
        assertEquals(Mode.FM, state.mode);
        assertEquals(1, state.filter);
    }

    @Test
    public void repeaterOffsetAndTones() {
        // Measured 2026-12-24 after setting 7.6 MHz and 77.0 Hz; 16 5D 02 = TSQL
        apply("fe fe e0 a4 0c 00 60 07 fd");
        apply("fe fe e0 a4 1b 00 00 07 70 fd");
        apply("fe fe e0 a4 1b 01 00 08 85 fd");
        apply("fe fe e0 a4 16 5d 02 fd");
        assertEquals(7600000L, state.duplexOffset);
        assertEquals(770, state.repeaterTone);
        assertEquals(885, state.tsqlTone);
        assertEquals(2, state.function(Function.TONE_SQUELCH));
    }

    @Test
    public void transceiveBroadcasts() {
        apply("fe fe 00 a4 00 00 00 60 96 00 fd");
        apply("fe fe 00 a4 01 06 01 fd");
        assertEquals(96600000L, state.frequency);
        assertEquals(Mode.WFM, state.mode);
    }

    @Test
    public void realTransmitShowsPowerAndCurrent() {
        apply("fe fe e0 a4 1c 00 01 fd");
        assertFalse("PTT alone is not TX", state.transmitting);
        apply("fe fe e0 a4 15 11 00 16 fd");
        apply("fe fe e0 a4 15 16 00 38 fd");
        assertTrue(state.transmitting);
        assertEquals(16, state.po);
        assertEquals(38, state.id);
    }

    @Test
    public void refusedTransmitHasNoPower() {
        apply("fe fe e0 a4 1c 00 01 fd");
        apply("fe fe e0 a4 15 11 00 00 fd");
        apply("fe fe e0 a4 15 16 00 00 fd");
        assertTrue(state.pttOn);
        assertFalse(state.transmitting);
    }

    @Test
    public void pttOffClearsMeters() {
        apply("fe fe e0 a4 1c 00 01 fd");
        apply("fe fe e0 a4 15 11 00 16 fd");
        apply("fe fe e0 a4 1c 00 00 fd");
        assertFalse(state.transmitting);
        assertEquals(0, state.po);
    }

    @Test
    public void levelsAndFunctions() {
        apply("fe fe e0 a4 14 0a 00 19 fd");
        apply("fe fe e0 a4 16 02 01 fd");
        apply("fe fe e0 a4 15 15 01 14 fd");
        assertEquals(19, state.level(Level.RF_POWER));
        assertEquals(1, state.function(Function.PREAMP));
        assertEquals(114, state.vd);
    }

    @Test
    public void recentUserChangeIsKept() {
        state.setLevel(Level.AF_GAIN, 200);
        recentKey = Keys.level(Level.AF_GAIN);
        apply("fe fe e0 a4 14 01 00 50 fd");
        assertEquals(200, state.level(Level.AF_GAIN));
    }

    @Test
    public void scopeSettings() {
        apply("fe fe e0 a4 27 14 00 02 fd");
        apply("fe fe e0 a4 27 15 00 00 50 00 00 00 fd");
        apply("fe fe e0 a4 27 19 00 05 50 01 fd");
        assertEquals(2, state.scopeMode);
        assertEquals(5000, state.scopeSpan);
        assertEquals(-55, state.scopeRef);
    }

    @Test
    public void filterWidth() {
        state.mode = Mode.USB;
        apply("fe fe e0 a4 1a 03 31 fd");
        assertEquals(2700, state.filterWidth);
    }
}

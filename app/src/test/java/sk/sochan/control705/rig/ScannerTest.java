package sk.sochan.control705.rig;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** The software scan against the fake radio. */
public class ScannerTest {

    private static final long FROM = 145000000;
    private static final long TO = 145100000;
    private static final long STEP = 12500;
    private static final long BUSY = 145050000;

    private final FakeIc705 radio = new FakeIc705();
    private Rig rig;

    @Before
    public void connect() throws InterruptedException {
        rig = new Rig(radio, new Rig.Listener() {
            @Override
            public void onStateChanged() {
            }

            @Override
            public void onSweep(byte[] pixels, long startHz, long endHz, int mode, boolean outOfRange) {
            }

            @Override
            public void onEvent(int event, String detail) {
            }
        });
        radio.attach(rig);
        rig.start("IC-705", 0xa4);
        Thread.sleep(1500);
        rig.setFrequency(FROM);
        Thread.sleep(1000);
    }

    @After
    public void disconnect() {
        rig.stop();
    }

    @Test
    public void holdsOnABusyChannel() throws InterruptedException {
        radio.busyHz = BUSY;
        rig.startScan(FROM, TO, STEP, false);
        Thread.sleep(2500); // 4 channels to go, ~150 ms each
        RigState s = rig.snapshot();
        assertTrue(s.scanning);
        assertTrue(s.scanHolding);
        assertEquals(BUSY, s.frequency);
    }

    @Test
    public void goesOnWhenTheChannelGetsQuiet() throws InterruptedException {
        radio.busyHz = BUSY;
        rig.startScan(FROM, TO, STEP, false);
        Thread.sleep(2500);
        radio.busyHz = 0;
        Thread.sleep(Scanner.RESUME_MS + 1000);
        RigState s = rig.snapshot();
        assertTrue(s.scanning);
        assertFalse(s.frequency == BUSY && s.scanHolding);
    }

    @Test
    public void voiceOnlySkipsAChannelWithoutVoice() throws InterruptedException {
        radio.busyHz = BUSY; // a carrier: squelch open, no voice
        rig.startScan(FROM, TO, STEP, true);
        Thread.sleep(1500);
        assertTrue(rig.snapshot().scanHolding);
        Thread.sleep(Scanner.NO_VOICE_MS + 500);
        assertFalse("skipped", rig.snapshot().frequency == BUSY && rig.snapshot().scanHolding);
        // Locked out: a full round later it doesn't stop there again
        Thread.sleep(2500);
        assertFalse(rig.snapshot().scanHolding);
    }

    @Test
    public void voiceKeepsTheHold() throws InterruptedException {
        radio.busyHz = BUSY;
        rig.startScan(FROM, TO, STEP, true);
        Thread.sleep(1500);
        rig.setVoice(true);
        Thread.sleep(Scanner.NO_VOICE_MS + 500);
        assertTrue(rig.snapshot().scanHolding);
        assertEquals(BUSY, rig.snapshot().frequency);
    }

    @Test
    public void tuningOrPttStopsTheScan() throws InterruptedException {
        rig.startScan(FROM, TO, STEP, false);
        Thread.sleep(500);
        rig.setFrequency(145500000);
        assertFalse(rig.snapshot().scanning);

        rig.startScan(FROM, TO, STEP, false);
        Thread.sleep(500);
        rig.setPtt(true);
        assertFalse(rig.snapshot().scanning);
        rig.setPtt(false);
    }
}

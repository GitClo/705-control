package sk.sochan.control705.rig;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import sk.sochan.control705.radio.Band;
import sk.sochan.control705.radio.Level;
import sk.sochan.control705.radio.Region;

/** The rig against a fake radio that behaves like the measured IC-705. */
public class RigTest {

    private final FakeIc705 radio = new FakeIc705();
    private final List<Integer> events = Collections.synchronizedList(new ArrayList<Integer>());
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
                events.add(event);
            }
        });
        radio.attach(rig);
        rig.start("IC-705", 0xa4);
        Thread.sleep(1500);
    }

    @After
    public void disconnect() {
        rig.stop();
    }

    @Test
    public void onAfterConnecting() {
        assertEquals(RigState.YES, rig.snapshot().poweredOn);
        assertEquals(14074000L, rig.snapshot().frequency);
        assertTrue(events.isEmpty());
    }

    @Test
    public void staysOnWhenFmRefusesSomeReads() throws InterruptedException {
        radio.fm = true;
        Thread.sleep(6000); // a few rounds of settings polling, filter width and PBT get NG
        assertEquals(RigState.YES, rig.snapshot().poweredOn);
        assertTrue(rig.snapshot().refusals > 0);
        assertFalse(events.contains(Rig.EVENT_POWERED_OFF));
    }

    @Test
    public void powerOffAndOn() throws InterruptedException {
        rig.powerOff();
        Thread.sleep(500);
        assertEquals(RigState.NO, rig.snapshot().poweredOn);
        assertTrue(events.contains(Rig.EVENT_POWERED_OFF));

        rig.setLevel(Level.AF_GAIN, 10); // ignored in standby
        rig.powerOn();
        Thread.sleep(2500);
        assertEquals(RigState.YES, rig.snapshot().poweredOn);
        assertTrue(events.contains(Rig.EVENT_POWERED_ON));
    }

    @Test
    public void noticesStandbyFromRefusedHeartbeat() throws InterruptedException {
        radio.standby = true; // switched to standby by someone else
        Thread.sleep(3500);
        assertEquals(RigState.NO, rig.snapshot().poweredOn);
    }

    @Test
    public void transmitConfirmedByPowerOut() throws InterruptedException {
        rig.setPtt(true);
        Thread.sleep(600);
        assertTrue(rig.snapshot().transmitting);
        rig.setPtt(false);
        Thread.sleep(600);
        assertFalse(rig.snapshot().transmitting);
        assertFalse(events.contains(Rig.EVENT_TX_REFUSED));
    }

    @Test
    public void transmitRefused() throws InterruptedException {
        radio.txBlocked = true;
        rig.setPtt(true);
        Thread.sleep(1800);
        assertTrue(rig.snapshot().pttOn);
        assertFalse(rig.snapshot().transmitting);
        assertTrue(events.contains(Rig.EVENT_TX_REFUSED));
    }

    @Test
    public void bandRecallInsideTheBand() throws InterruptedException {
        Thread.sleep(300);
        radio.bandStackHz = 433500000;
        rig.gotoBand(seventyCm(Region.ONE));
        Thread.sleep(400);
        assertEquals(433500000, rig.snapshot().frequency);
    }

    @Test
    public void bandRecallOutsideTheRegionGoesToTheDefault() throws InterruptedException {
        // The radio's 70 cm register held 445 MHz; Region 1's band ends at 440
        Thread.sleep(300);
        radio.bandStackHz = 445000000;
        rig.gotoBand(seventyCm(Region.ONE));
        Thread.sleep(400);
        assertEquals(433500000, rig.snapshot().frequency);
    }

    private static Band seventyCm(Region region) {
        Band[] bands = Band.forRegion(region);
        return bands[Band.indexOf(bands, 435000000)];
    }

    @Test
    public void tunerMissing() throws InterruptedException {
        Thread.sleep(500);
        assertEquals(RigState.NO, rig.snapshot().tunerAvailable);
        rig.setTuner(2);
        assertTrue(events.contains(Rig.EVENT_TUNER_MISSING));
    }

    @Test
    public void noticesRadioNotListening() throws InterruptedException {
        Rig deafRig = new Rig(radio, new Rig.Listener() {
            @Override
            public void onStateChanged() {
            }

            @Override
            public void onSweep(byte[] pixels, long startHz, long endHz, int mode, boolean outOfRange) {
            }

            @Override
            public void onEvent(int event, String detail) {
                events.add(event);
            }
        });
        radio.deaf = true;
        radio.attach(deafRig);
        deafRig.start("IC-705", 0xa4);
        Thread.sleep(5000);
        deafRig.stop();
        assertEquals(1, Collections.frequency(events, Rig.EVENT_NOT_LISTENING));
    }

    @Test
    public void shortGapsLaterAreNotDeafness() throws InterruptedException {
        radio.deaf = true; // answered at the start, then nothing for 5 s
        Thread.sleep(5000);
        radio.deaf = false;
        Thread.sleep(1000);
        assertFalse(events.contains(Rig.EVENT_NOT_LISTENING));
    }

    @Test
    public void noticesRadioGoingDeafLater() throws InterruptedException {
        radio.deaf = true; // ~40 commands x 300 ms
        Thread.sleep(16000);
        assertEquals(1, Collections.frequency(events, Rig.EVENT_NOT_LISTENING));
    }

    @Test
    public void listeningRadioRaisesNoAlarm() throws InterruptedException {
        Thread.sleep(5000);
        assertFalse(events.contains(Rig.EVENT_NOT_LISTENING));
    }

    @Test
    public void answersWithoutEchoAreEnough() throws InterruptedException {
        radio.noEcho = true;
        Thread.sleep(5000);
        assertFalse(events.contains(Rig.EVENT_NOT_LISTENING));
    }

    @Test
    public void setFrequency() throws InterruptedException {
        rig.setFrequency(7074000);
        assertEquals(7074000L, rig.snapshot().frequency);
        Thread.sleep(2000); // past the hold time, then polled again from the radio
        assertEquals(7074000L, rig.snapshot().frequency);
    }
}

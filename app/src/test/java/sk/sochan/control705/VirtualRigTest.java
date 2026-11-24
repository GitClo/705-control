package sk.sochan.control705;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.Assume;
import org.junit.Test;

import sk.sochan.control705.lan.ConnectionSettings;
import sk.sochan.control705.lan.LanConnection;
import sk.sochan.control705.rig.Rig;
import sk.sochan.control705.rig.RigState;

/**
 * The whole stack against wfweb's virtualrig (tools/virtualrig in the wfweb
 * sources): {@code virtualrig --rigs 2 --civ a4 --control-port 0}, user and
 * password "wfweb". Runs only with VIRTUAL_RIG=127.0.0.1 in the environment.
 */
public class VirtualRigTest {

    @Test
    public void connectTuneAndTransmit() throws Exception {
        String host = System.getenv("VIRTUAL_RIG");
        Assume.assumeTrue("set VIRTUAL_RIG to the virtual rig's address", host != null);

        ConnectionSettings settings = new ConnectionSettings();
        settings.host = host;
        settings.username = "wfweb";
        settings.password = "wfweb";

        final AtomicInteger sweeps = new AtomicInteger();
        final AtomicLong audioBytes = new AtomicLong();
        final AtomicInteger notListening = new AtomicInteger();
        final Rig[] rig = new Rig[1];
        final LanConnection[] link = new LanConnection[1];
        link[0] = new LanConnection(settings, null, new LanConnection.Listener() {
            @Override
            public void onProgress(String message) {
            }

            @Override
            public void onFailed(String message, boolean retry) {
                System.out.println("failed: " + message);
            }

            @Override
            public void onReady(String radioName, int civAddress) {
                rig[0].start(radioName, civAddress);
            }

            @Override
            public void onCivData(byte[] data) {
                rig[0].onCivData(data);
            }

            @Override
            public void onRxAudio(byte[] pcm) {
                audioBytes.addAndGet(pcm.length);
            }
        });
        rig[0] = new Rig(new Rig.Sender() {
            @Override
            public void sendCiv(byte[] frame) {
                link[0].sendCiv(frame);
            }
        }, new Rig.Listener() {
            @Override
            public void onStateChanged() {
            }

            @Override
            public void onSweep(byte[] pixels, long startHz, long endHz, int mode, boolean outOfRange) {
                sweeps.incrementAndGet();
            }

            @Override
            public void onEvent(int event, String detail) {
                if (event == Rig.EVENT_NOT_LISTENING) {
                    notListening.incrementAndGet();
                }
            }
        });

        link[0].open();
        Thread.sleep(3000);
        RigState s = rig[0].snapshot();
        assertEquals(RigState.YES, s.poweredOn);
        assertTrue("frequency", s.frequency > 0);
        assertTrue("scope sweeps", sweeps.get() > 0);
        assertTrue("RX audio", audioBytes.get() > 0);

        rig[0].setFrequency(7074000);
        Thread.sleep(1500);
        assertEquals(7074000L, rig[0].snapshot().frequency);

        rig[0].setPtt(true);
        link[0].sendAudio(new byte[1920]);
        Thread.sleep(800);
        // The virtual rig reports PTT but no Po or Id, so "transmitting" stays false there
        assertTrue("PTT", rig[0].snapshot().pttOn);
        rig[0].setPtt(false);
        Thread.sleep(500);

        // Over 3 s of commands: the echo watchdog must have seen echoes
        assertFalse("radio not listening", notListening.get() > 0);
        System.out.println(link[0].stats());
        rig[0].stop();
        link[0].close();
    }
}

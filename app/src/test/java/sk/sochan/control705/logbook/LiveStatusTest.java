package sk.sochan.control705.logbook;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import sk.sochan.control705.radio.Mode;

public class LiveStatusTest {

    private final LiveStatus status = new LiveStatus();

    @Test
    public void reportsOnceTheVfoSettles() {
        assertNull(status.update(145500000, Mode.FM, false, 5, 0));
        assertNull(status.update(145500000, Mode.FM, false, 5, 500));
        LiveStatus.Report r = status.update(145500000, Mode.FM, false, 5, 1000);
        assertNotNull(r);
        assertEquals("FM", r.mode);
        status.sent(r);
        // Nothing new: nothing to send
        assertNull(status.update(145500000, Mode.FM, false, 5, 5000));
    }

    @Test
    public void tuningAcrossTheBandSendsNothingUntilItStops() {
        for (int i = 0; i < 20; i++) {
            assertNull(status.update(14000000 + i * 1000, Mode.USB, false, 10, i * 200));
        }
        assertNull(status.update(14019000, Mode.USB, false, 10, 4500));
        assertNotNull(status.update(14019000, Mode.USB, false, 10, 4800));
    }

    @Test
    public void retriesAFailedReportLater() {
        status.update(7100000, Mode.LSB, false, 5, 0);
        assertNotNull(status.update(7100000, Mode.LSB, false, 5, 1000));
        // Not sent (Wavelog unreachable): not again right away
        assertNull(status.update(7100000, Mode.LSB, false, 5, 2000));
        assertNotNull(status.update(7100000, Mode.LSB, false, 5, 1000 + LiveStatus.RETRY_MS));
    }

    @Test
    public void forgetSendsTheSameStateAgain() {
        status.update(7100000, Mode.LSB, false, 5, 0);
        status.sent(status.update(7100000, Mode.LSB, false, 5, 1000));
        status.forget();
        assertNotNull(status.update(7100000, Mode.LSB, false, 5, 1500));
    }

    @Test
    public void unknownStateIsNotReported() {
        assertNull(status.update(0, Mode.FM, false, 5, 0));
        assertNull(status.update(145500000, -1, false, 5, 5000));
    }

    @Test
    public void modeNamesForWavelog() {
        assertEquals("USB", LiveStatus.modeName(Mode.USB, false));
        assertEquals("PKTUSB", LiveStatus.modeName(Mode.USB, true));
        assertEquals("CW", LiveStatus.modeName(Mode.CW_R, false));
        assertEquals("RTTY", LiveStatus.modeName(Mode.RTTY_R, false));
        assertEquals("FM", LiveStatus.modeName(Mode.WFM, false));
        assertEquals("DSTAR", LiveStatus.modeName(Mode.DV, false));
    }
}

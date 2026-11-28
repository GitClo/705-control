package sk.sochan.control705.logbook;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import sk.sochan.control705.radio.Mode;

public class QsoTest {

    /** 2026-11-29 14:30:05 UTC */
    private static final long TIME = 1795962605000L;

    @Test
    public void fmContactOn70cm() {
        String adif = new Qso(" om1abc ", TIME, 433500000, Mode.FM, "", "57", "Jano", "", 5).adif();
        assertEquals("<CALL:6>OM1ABC <QSO_DATE:8>20261129 <TIME_ON:6>143005 <BAND:4>70cm "
                + "<FREQ:10>433.500000 <MODE:2>FM <RST_SENT:2>59 <RST_RCVD:2>57 <NAME:4>Jano <TX_PWR:1>5 <EOR>", adif);
    }

    @Test
    public void sidebandIsSsbWithSubmode() {
        String adif = new Qso("OK1XY", TIME, 14200000, Mode.USB, "", "", "", "", -1).adif();
        assertTrue(adif.contains("<BAND:3>20m <FREQ:9>14.200000 <MODE:3>SSB <SUBMODE:3>USB "));
        assertFalse(adif.contains("TX_PWR"));
    }

    @Test
    public void cwReportsHaveThreeDigits() {
        String adif = new Qso("DL1AA", TIME, 7030000, Mode.CW_R, "", "", "", "", 5).adif();
        assertTrue(adif.contains("<MODE:2>CW <RST_SENT:3>599 <RST_RCVD:3>599 "));
    }

    @Test
    public void lengthsCountCharacters() {
        // Wavelog reads ADIF with mb_substr: "Ľubo" is 4 characters, not 5 bytes
        assertTrue(new Qso("OM1ABC", TIME, 145500000, Mode.FM, "", "", "Ľubo", "", 5).adif().contains("<NAME:4>Ľubo "));
    }

    @Test
    public void noBandOutsideAmateurBands() {
        assertFalse(new Qso("X", TIME, 118000000, Mode.AM, "", "", "", "", -1).adif().contains("BAND"));
    }

    @Test
    public void reportsAreRsOrRst() {
        assertTrue(Qso.validReport("", Mode.FM));
        assertTrue(Qso.validReport("57", Mode.USB));
        assertTrue(Qso.validReport("579", Mode.CW));
        assertFalse(Qso.validReport("99999", Mode.FM));
        assertFalse(Qso.validReport("69", Mode.FM));     // readability is 1-5
        assertFalse(Qso.validReport("50", Mode.FM));     // strength 1-9
        assertFalse(Qso.validReport("579", Mode.FM));    // no tone in phone
        assertFalse(Qso.validReport("57", Mode.CW));     // CW needs the tone
    }
}

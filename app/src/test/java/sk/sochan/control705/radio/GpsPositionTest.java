package sk.sochan.control705.radio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import sk.sochan.control705.civ.Hex;

/** The layout of 23 00 as measured on the IC-705; the places here are made up, not the measured one. */
public class GpsPositionTest {

    /** Latitude, longitude, then altitude, course, speed and UTC time as the radio sends them. */
    private static GpsPosition parse(String data) {
        byte[] b = Hex.parse(data + " 00 22 76 00 03 28 00 00 29 20 26 11 29 15 23 46");
        return GpsPosition.parse(b, 0, b.length);
    }

    @Test
    public void prague() {
        // 50° 05.1234' N, 014° 25.5678' E
        GpsPosition p = parse("50 05 12 34 01  00 14 25 56 78 01");
        assertEquals(50.085390, p.latitude, 1e-6);
        assertEquals(14.426130, p.longitude, 1e-6);
        assertEquals("JO70fc", p.locator());
    }

    @Test
    public void southAndWest() {
        // Sydney, 33° 51.0000' S, 151° 12.0000' E: QF56od
        assertEquals("QF56od", parse("33 51 00 00 00  01 51 12 00 00 01").locator());
        // 40° 42.0000' N, 074° 00.0000' W (New York harbour): FN30aq
        GpsPosition p = parse("40 42 00 00 01  00 74 00 00 00 00");
        assertEquals(-74.0, p.longitude, 1e-9);
        assertEquals("FN30aq", p.locator());
    }

    @Test
    public void gpsSwitchedOffIsNoPosition() {
        // Measured: 23 00 FF
        byte[] off = Hex.parse("ff");
        assertNull(GpsPosition.parse(off, 0, off.length));
    }

    @Test
    public void noFixIsNoPosition() {
        assertNull(parse("00 00 00 00 00  00 00 00 00 00 00"));
        assertNull(GpsPosition.parse(new byte[5], 0, 5));
    }
}

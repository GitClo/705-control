package sk.sochan.control705.radio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BandTest {

    private static String bandAt(Region region, long hz) {
        Band[] bands = Band.forRegion(region);
        int i = Band.indexOf(bands, hz);
        return i < 0 ? "none" : bands[i].name;
    }

    @Test
    public void region1() {
        assertEquals("70cm", bandAt(Region.ONE, 433500000));
        assertEquals("none", bandAt(Region.ONE, 446000000));
        assertEquals("2m", bandAt(Region.ONE, 145500000));
        assertEquals("none", bandAt(Region.ONE, 146520000));
        assertEquals("none", bandAt(Region.ONE, 7250000));
        assertEquals("none", bandAt(Region.ONE, 1805000));
    }

    @Test
    public void region2() {
        assertEquals("70cm", bandAt(Region.TWO, 446000000));
        assertEquals("2m", bandAt(Region.TWO, 146520000));
        assertEquals("40m", bandAt(Region.TWO, 7250000));
        assertEquals("80m", bandAt(Region.TWO, 3950000));
        assertEquals("60m", bandAt(Region.TWO, 5405000));
    }

    @Test
    public void region3() {
        assertEquals("70cm", bandAt(Region.THREE, 435000000));
        assertEquals("none", bandAt(Region.THREE, 425000000));
        assertEquals("2m", bandAt(Region.THREE, 147000000));
        assertEquals("none", bandAt(Region.THREE, 7250000));
        assertEquals("80m", bandAt(Region.THREE, 3850000));
        assertEquals("none", bandAt(Region.THREE, 3950000));
    }

    @Test
    public void sameBandsEverywhere() {
        Band[] one = Band.forRegion(Region.ONE);
        for (Region r : Region.values()) {
            Band[] bands = Band.forRegion(r);
            assertEquals(one.length, bands.length);
            for (int i = 0; i < bands.length; i++) {
                assertEquals(one[i].name, bands[i].name);
                assertEquals(one[i].register, bands[i].register);
            }
        }
    }

    @Test
    public void defaultsInsideTheirBand() {
        for (Region r : Region.values()) {
            for (Band b : Band.forRegion(r)) {
                assertTrue(r + " " + b.name, b.defaultHz >= b.startHz && b.defaultHz <= b.endHz);
            }
        }
    }

    @Test
    public void regionNumbers() {
        for (Region r : Region.values()) {
            assertEquals(r, Region.of(r.number()));
        }
        assertEquals(Region.ONE, Region.of(0));
    }
}

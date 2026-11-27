package sk.sochan.control705.radio;

/**
 * IC-705 bands, with the radio's band stacking register number where it
 * has one. Amateur band edges follow the IARU region; national rules may
 * be narrower. The edges only mark which band the VFO is in: the radio
 * decides where it transmits.
 */
public final class Band {

    public final String name;
    public final long startHz;
    public final long endHz;
    /** Band stacking register, 0 if the radio has none for this band. */
    public final int register;
    /** Where to go without a register. */
    public final long defaultHz;
    public final int defaultMode;

    private Band(String name, long startHz, long endHz, int register, long defaultHz, int defaultMode) {
        this.name = name;
        this.startHz = startHz;
        this.endHz = endHz;
        this.register = register;
        this.defaultHz = defaultHz;
        this.defaultMode = defaultMode;
    }

    /** The same names in the same order for every region; general coverage comes last. */
    public static Band[] forRegion(Region r) {
        return new Band[]{
                new Band("160m", pick(r, 1810000, 1800000, 1800000), 2000000, 1, 1840000, Mode.LSB),
                new Band("80m", 3500000, pick(r, 3800000, 4000000, 3900000), 2, 3700000, Mode.LSB),
                // Region 2: the US and Canadian channels reach beyond the WRC-15 band
                new Band("60m", pick(r, 5351500, 5330500, 5351500), pick(r, 5366500, 5406400, 5366500), 0,
                        5357000, Mode.USB),
                // 7.2-7.3 MHz is amateur only in Region 2 (ITU)
                new Band("40m", 7000000, pick(r, 7200000, 7300000, 7200000), 3, 7100000, Mode.LSB),
                new Band("30m", 10100000, 10150000, 4, 10136000, Mode.USB),
                new Band("20m", 14000000, 14350000, 5, 14200000, Mode.USB),
                new Band("17m", 18068000, 18168000, 6, 18130000, Mode.USB),
                new Band("15m", 21000000, 21450000, 7, 21250000, Mode.USB),
                new Band("12m", 24890000, 24990000, 8, 24940000, Mode.USB),
                new Band("10m", 28000000, 29700000, 9, 28500000, Mode.USB),
                new Band("6m", 50000000, pick(r, 52000000, 54000000, 54000000), 10, 50150000, Mode.USB),
                new Band("WFM", 74800000, 108000000, 11, 88000000, Mode.WFM),
                new Band("AIR", 108000000, 137000000, 0, 118000000, Mode.AM),
                new Band("2m", 144000000, pick(r, 146000000, 148000000, 148000000), 13,
                        pick(r, 145500000, 146520000, 145500000), Mode.FM),
                new Band("70cm", pick(r, 430000000, 420000000, 430000000), pick(r, 440000000, 450000000, 440000000),
                        14, pick(r, 433500000, 446000000, 433500000), Mode.FM),
                new Band("GEN", 10000, 470000000, 15, 7000000, Mode.AM),
        };
    }

    /** The band the frequency is in, or -1. General coverage is never picked, it covers everything. */
    public static int indexOf(Band[] bands, long hz) {
        for (int i = 0; i < bands.length - 1; i++) {
            if (hz >= bands[i].startHz && hz <= bands[i].endHz) {
                return i;
            }
        }
        return -1;
    }

    private static long pick(Region r, long one, long two, long three) {
        return r == Region.ONE ? one : r == Region.TWO ? two : three;
    }
}

package sk.sochan.control705.radio;

/** IC-705 bands, with the radio's band stacking register number where it has one. */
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

    public static final Band[] ALL = {
            new Band("160m", 1800000, 2000000, 1, 1840000, Mode.LSB),
            new Band("80m", 3500000, 4000000, 2, 3700000, Mode.LSB),
            new Band("60m", 5250000, 5450000, 0, 5357000, Mode.USB),
            new Band("40m", 7000000, 7300000, 3, 7100000, Mode.LSB),
            new Band("30m", 10100000, 10150000, 4, 10136000, Mode.USB),
            new Band("20m", 14000000, 14350000, 5, 14200000, Mode.USB),
            new Band("17m", 18068000, 18168000, 6, 18130000, Mode.USB),
            new Band("15m", 21000000, 21450000, 7, 21250000, Mode.USB),
            new Band("12m", 24890000, 24990000, 8, 24940000, Mode.USB),
            new Band("10m", 28000000, 29700000, 9, 28500000, Mode.USB),
            new Band("6m", 50000000, 54000000, 10, 50150000, Mode.USB),
            new Band("WFM", 74800000, 108000000, 11, 88000000, Mode.WFM),
            new Band("AIR", 108000000, 137000000, 0, 118000000, Mode.AM),
            new Band("2m", 144000000, 148000000, 13, 145500000, Mode.FM),
            new Band("70cm", 420000000, 450000000, 14, 433500000, Mode.FM),
            new Band("GEN", 10000, 470000000, 15, 7000000, Mode.AM),
    };

    /** The general coverage band is never picked here, it covers everything. */
    public static int indexOf(long hz) {
        for (int i = 0; i < ALL.length - 1; i++) {
            if (hz >= ALL[i].startHz && hz <= ALL[i].endHz) {
                return i;
            }
        }
        return -1;
    }
}

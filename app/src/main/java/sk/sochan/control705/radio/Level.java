package sk.sochan.control705.radio;

/** Settings with a 0..255 value (CI-V 14 xx). */
public enum Level {
    AF_GAIN(0x01),
    RF_GAIN(0x02),
    SQUELCH(0x03),
    NR(0x06),
    PBT_INNER(0x07),
    PBT_OUTER(0x08),
    RF_POWER(0x0a),
    MIC_GAIN(0x0b),
    /** 0..255 = 6..48 WPM */
    KEY_SPEED(0x0c),
    COMP(0x0e),
    NB(0x12),
    MONITOR(0x15),
    VOX(0x16);

    public final int sub;

    Level(int sub) {
        this.sub = sub;
    }

    public static Level forSub(int sub) {
        for (Level l : values()) {
            if (l.sub == sub) {
                return l;
            }
        }
        return null;
    }
}

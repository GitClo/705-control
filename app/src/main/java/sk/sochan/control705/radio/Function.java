package sk.sochan.control705.radio;

/** On/off and few-step settings (CI-V 16 xx). */
public enum Function {
    /** 0 off, 1 PRE 1, 2 PRE 2 */
    PREAMP(0x02),
    /** 1 fast, 2 mid, 3 slow */
    AGC(0x12),
    NB(0x22),
    NR(0x40),
    AUTO_NOTCH(0x41),
    COMPRESSOR(0x44),
    MONITOR(0x45),
    VOX(0x46),
    /** 0 off, 1 semi, 2 full */
    BREAK_IN(0x47),
    MANUAL_NOTCH(0x48),
    DIAL_LOCK(0x50),
    /** 0 off, 1 TONE, 2 TSQL; higher values are DTCS variants */
    TONE_SQUELCH(0x5d);

    public final int sub;

    Function(int sub) {
        this.sub = sub;
    }

    public static Function forSub(int sub) {
        for (Function f : values()) {
            if (f.sub == sub) {
                return f;
            }
        }
        return null;
    }
}

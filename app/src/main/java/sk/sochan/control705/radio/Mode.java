package sk.sochan.control705.radio;

/** Operating modes and their CI-V codes. */
public final class Mode {

    public static final int LSB = 0x00;
    public static final int USB = 0x01;
    public static final int AM = 0x02;
    public static final int CW = 0x03;
    public static final int RTTY = 0x04;
    public static final int FM = 0x05;
    public static final int WFM = 0x06;
    public static final int CW_R = 0x07;
    public static final int RTTY_R = 0x08;
    public static final int DV = 0x17;

    /** In the order the mode picker shows them: phone, CW, RTTY, the rest (four per row). */
    public static final int[] ALL = {LSB, USB, AM, FM, CW, CW_R, RTTY, RTTY_R, WFM, DV};

    private Mode() {
    }

    public static String name(int mode) {
        switch (mode) {
            case LSB: return "LSB";
            case USB: return "USB";
            case AM: return "AM";
            case CW: return "CW";
            case RTTY: return "RTTY";
            case FM: return "FM";
            case WFM: return "WFM";
            case CW_R: return "CW-R";
            case RTTY_R: return "RTTY-R";
            case DV: return "DV";
            default: return "?";
        }
    }

    /** Modes with an adjustable passband (filter width, PBT). */
    public static boolean hasPassband(int mode) {
        return mode != FM && mode != WFM && mode != DV;
    }
}

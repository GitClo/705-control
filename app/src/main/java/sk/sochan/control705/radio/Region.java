package sk.sochan.control705.radio;

/** IARU region: it decides where the amateur bands start and end. */
public enum Region {
    /** Europe, Africa, Middle East, northern Asia */
    ONE,
    /** The Americas */
    TWO,
    /** Asia and the Pacific */
    THREE;

    public int number() {
        return ordinal() + 1;
    }

    /** 1..3; anything else gives region 1. */
    public static Region of(int number) {
        return number == 2 ? TWO : number == 3 ? THREE : ONE;
    }
}

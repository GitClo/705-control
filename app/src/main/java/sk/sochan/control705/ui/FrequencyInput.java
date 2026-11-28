package sk.sochan.control705.ui;

import java.math.BigDecimal;

/**
 * What is typed on the frequency keypad: digits, one decimal point and the
 * unit. Typing stops where more digits can't mean anything: below 1 Hz,
 * or past nine digits. Plain Java.
 */
final class FrequencyInput {

    private static final int MAX_DIGITS = 9;

    private final StringBuilder text = new StringBuilder();
    private boolean khz;

    void digit(int d) {
        int point = text.indexOf(".");
        int decimals = point < 0 ? 0 : text.length() - point - 1;
        if (digits() >= MAX_DIGITS || point >= 0 && decimals >= (khz ? 3 : 6)) {
            return;
        }
        if (text.toString().equals("0")) {
            text.setLength(0); // no leading zeros
        }
        text.append((char) ('0' + d));
    }

    void point() {
        if (text.indexOf(".") < 0) {
            text.append(text.length() == 0 ? "0." : ".");
        }
    }

    void backspace() {
        if (text.length() > 0) {
            text.setLength(text.length() - 1);
        }
        if (text.toString().equals("0")) {
            text.setLength(0);
        }
    }

    void clear() {
        text.setLength(0);
    }

    void setKhz(boolean khz) {
        this.khz = khz;
    }

    boolean khz() {
        return khz;
    }

    String text() {
        return text.toString();
    }

    /** The frequency in Hz, 0 while nothing that means one is typed. */
    long hz() {
        if (digits() == 0) {
            return 0;
        }
        String t = text.charAt(text.length() - 1) == '.' ? text.substring(0, text.length() - 1) : text.toString();
        return new BigDecimal(t).scaleByPowerOfTen(khz ? 3 : 6).setScale(0, BigDecimal.ROUND_HALF_UP).longValue();
    }

    private int digits() {
        int n = 0;
        for (int i = 0; i < text.length(); i++) {
            if (Character.isDigit(text.charAt(i))) {
                n++;
            }
        }
        return n;
    }
}

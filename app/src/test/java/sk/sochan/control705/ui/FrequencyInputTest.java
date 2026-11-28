package sk.sochan.control705.ui;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class FrequencyInputTest {

    private final FrequencyInput in = new FrequencyInput();

    private void type(String keys) {
        for (char c : keys.toCharArray()) {
            if (c == '.') {
                in.point();
            } else if (c == '<') {
                in.backspace();
            } else {
                in.digit(c - '0');
            }
        }
    }

    @Test
    public void megahertz() {
        type("145.5");
        assertEquals("145.5", in.text());
        assertEquals(145500000, in.hz());
    }

    @Test
    public void kilohertz() {
        in.setKhz(true);
        type("7074");
        assertEquals(7074000, in.hz());
        type(".5");
        assertEquals(7074500, in.hz());
    }

    @Test
    public void theUnitCanChangeAfterTyping() {
        type("14074");
        in.setKhz(true);
        assertEquals(14074000, in.hz());
    }

    @Test
    public void pointFirstMeansZeroPoint() {
        type(".475");
        assertEquals("0.475", in.text());
        assertEquals(475000, in.hz());
    }

    @Test
    public void oneDecimalPointNoLeadingZero() {
        type("0433..5");
        assertEquals("433.5", in.text());
    }

    @Test
    public void nothingBelowOneHertz() {
        type("14.0740001");
        assertEquals("14.074000", in.text());
        in.clear();
        in.setKhz(true);
        type("7074.1234");
        assertEquals("7074.123", in.text());
    }

    @Test
    public void backspaceAndEmpty() {
        type("1.<<");
        assertEquals("", in.text());
        assertEquals(0, in.hz());
        type("0.<");
        assertEquals("", in.text());
    }
}

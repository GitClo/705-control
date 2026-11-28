package sk.sochan.control705.logbook;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import sk.sochan.control705.radio.Band;
import sk.sochan.control705.radio.Mode;
import sk.sochan.control705.radio.Region;

/**
 * One contact, as the operator logs it: the callsign and reports typed in,
 * frequency, mode and power taken from the radio. Written as an ADIF
 * record for Wavelog. Plain Java.
 */
public final class Qso {

    /** ADIF bands are the widest edges of all regions, which Region 2's table has. */
    private static final Band[] ADIF_BANDS = Band.forRegion(Region.TWO);

    public final String call;
    public final long utcMillis;
    public final long hz;
    public final int mode;
    /** Empty for the usual report of the mode (59 or 599). */
    public final String rstSent;
    public final String rstReceived;
    public final String name;
    public final String comment;
    /** Whole watts, negative if unknown. */
    public final int watts;

    public Qso(String call, long utcMillis, long hz, int mode, String rstSent, String rstReceived, String name,
               String comment, int watts) {
        this.call = call.trim().toUpperCase(Locale.ROOT);
        this.utcMillis = utcMillis;
        this.hz = hz;
        this.mode = mode;
        this.rstSent = rstSent.trim();
        this.rstReceived = rstReceived.trim();
        this.name = name.trim();
        this.comment = comment.trim();
        this.watts = watts;
    }

    /** 599 where the report has a tone part (CW, RTTY), else 59. */
    public static String usualReport(int mode) {
        return reportHasTone(mode) ? "599" : "59";
    }

    /**
     * Empty (the usual report), or RS for phone (readability 1-5, strength
     * 1-9, e.g. 57) and RST for CW and RTTY (plus tone 1-9, e.g. 579).
     */
    public static boolean validReport(String report, int mode) {
        String r = report.trim();
        return r.isEmpty() || r.matches(reportHasTone(mode) ? "[1-5][1-9][1-9]" : "[1-5][1-9]");
    }

    /** CW and RTTY reports have a tone part (RST), phone reports don't (RS). */
    public static boolean reportHasTone(int mode) {
        return mode == Mode.CW || mode == Mode.CW_R || mode == Mode.RTTY || mode == Mode.RTTY_R;
    }

    /** The record, ending with <EOR>. */
    public String adif() {
        StringBuilder b = new StringBuilder();
        field(b, "CALL", call);
        field(b, "QSO_DATE", utc("yyyyMMdd"));
        field(b, "TIME_ON", utc("HHmmss"));
        int band = Band.indexOf(ADIF_BANDS, hz);
        // Amateur bands are the ones named in metres; WFM and AIR are receive ranges
        if (band >= 0 && ADIF_BANDS[band].name.endsWith("m")) {
            field(b, "BAND", ADIF_BANDS[band].name);
        }
        field(b, "FREQ", String.format(Locale.US, "%.6f", hz / 1e6));
        field(b, "MODE", adifMode());
        field(b, "SUBMODE", adifSubmode());
        field(b, "RST_SENT", rstSent.isEmpty() ? usualReport(mode) : rstSent);
        field(b, "RST_RCVD", rstReceived.isEmpty() ? usualReport(mode) : rstReceived);
        field(b, "NAME", name);
        field(b, "COMMENT", comment);
        if (watts >= 0) {
            field(b, "TX_PWR", String.valueOf(watts));
        }
        return b.append("<EOR>").toString();
    }

    /** ADIF mode: sidebands are SSB, reverse CW and RTTY are the same mode. */
    private String adifMode() {
        switch (mode) {
            case Mode.LSB:
            case Mode.USB: return "SSB";
            case Mode.CW:
            case Mode.CW_R: return "CW";
            case Mode.RTTY:
            case Mode.RTTY_R: return "RTTY";
            case Mode.WFM: return "FM";
            case Mode.DV: return "DIGITALVOICE";
            default: return Mode.name(mode);
        }
    }

    private String adifSubmode() {
        switch (mode) {
            case Mode.LSB: return "LSB";
            case Mode.USB: return "USB";
            case Mode.DV: return "DSTAR";
            default: return "";
        }
    }

    private String utc(String pattern) {
        SimpleDateFormat f = new SimpleDateFormat(pattern, Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(new Date(utcMillis));
    }

    /** <NAME:length>value; empty values are left out. Wavelog counts characters, not bytes. */
    private static void field(StringBuilder b, String name, String value) {
        if (!value.isEmpty()) {
            b.append('<').append(name).append(':').append(value.codePointCount(0, value.length())).append('>')
                    .append(value).append(' ');
        }
    }
}

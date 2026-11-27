package sk.sochan.control705.logbook;

import sk.sochan.control705.radio.Mode;

/**
 * What Wavelog's Live QSO should show, and when to tell it. Wavelog asks to
 * be told only about changes, so a report goes out once the VFO has stayed
 * put for a second (not for every step of the dial) and only if it differs
 * from what Wavelog already has. A failed report is tried again later.
 * Plain logic driven by update(); one thread.
 */
public final class LiveStatus {

    /** The VFO must stay put this long: tuning across a band sends nothing. */
    static final int SETTLE_MS = 1000;
    /** After a failed report, wait this long before trying again. */
    static final int RETRY_MS = 30000;

    /** One state of the radio as Wavelog sees it. */
    public static final class Report {
        public final long hz;
        public final String mode;
        /** Whole watts, negative if unknown. */
        public final int watts;

        Report(long hz, String mode, int watts) {
            this.hz = hz;
            this.mode = mode;
            this.watts = watts;
        }

        boolean sameAs(Report r) {
            return r != null && r.hz == hz && r.mode.equals(mode) && r.watts == watts;
        }

        @Override
        public String toString() {
            return hz + " Hz " + mode + (watts >= 0 ? " " + watts + " W" : "");
        }
    }

    private Report sent;
    private Report seen;
    private long seenSince;
    private Report tried;
    private long triedAt;

    /** The radio's state now. Returns a report to send, or null. */
    public Report update(long hz, int mode, boolean data, int watts, long now) {
        if (hz <= 0 || mode < 0) {
            return null;
        }
        Report r = new Report(hz, modeName(mode, data), watts);
        if (!r.sameAs(seen)) {
            seen = r;
            seenSince = now;
            return null;
        }
        if (now - seenSince < SETTLE_MS || r.sameAs(sent)) {
            return null;
        }
        if (r.sameAs(tried) && now - triedAt < RETRY_MS) {
            return null;
        }
        tried = r;
        triedAt = now;
        return r;
    }

    /** Wavelog took the report. */
    public void sent(Report r) {
        sent = r;
    }

    /** Send the current state again (new connection, new settings). */
    public void forget() {
        sent = null;
        tried = null;
    }

    /**
     * Mode names as CAT bridges send them (hamlib style), which Wavelog maps
     * to ADIF modes: the reverse sidebands are the same mode in the log,
     * data on a phone mode is PKTUSB and the like.
     */
    static String modeName(int mode, boolean data) {
        switch (mode) {
            case Mode.LSB: return data ? "PKTLSB" : "LSB";
            case Mode.USB: return data ? "PKTUSB" : "USB";
            case Mode.AM: return "AM";
            case Mode.CW:
            case Mode.CW_R: return "CW";
            case Mode.RTTY:
            case Mode.RTTY_R: return "RTTY";
            case Mode.FM: return data ? "PKTFM" : "FM";
            case Mode.WFM: return "FM";
            case Mode.DV: return "DSTAR";
            default: return Mode.name(mode);
        }
    }
}

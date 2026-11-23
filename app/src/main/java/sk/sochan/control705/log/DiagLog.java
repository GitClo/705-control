package sk.sochan.control705.log;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * In-memory log for the diagnostics screen. Plain Java so the protocol
 * code can be tested off-device; the app adds a sink that mirrors to logcat.
 */
public final class DiagLog {

    public interface Sink {
        void log(String tag, String message);
    }

    private static final int MAX_LINES = 600;
    private static final ArrayDeque<String> lines = new ArrayDeque<>();
    private static final SimpleDateFormat TIME = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);
    private static volatile Sink sink;
    private static volatile Sink tap;
    private static long total;

    private DiagLog() {
    }

    public static void setSink(Sink s) {
        sink = s;
    }

    /** A second listener, used by the radio test to put protocol messages in its own log. */
    public static void setTap(Sink s) {
        tap = s;
    }

    public static void i(String tag, String message) {
        String line;
        synchronized (lines) {
            line = TIME.format(new Date()) + " " + tag + ": " + message;
            lines.addLast(line);
            total++;
            while (lines.size() > MAX_LINES) {
                lines.removeFirst();
            }
        }
        Sink s = sink;
        if (s != null) {
            s.log(tag, message);
        }
        Sink t = tap;
        if (t != null) {
            t.log(tag, message);
        }
    }

    public static List<String> lines() {
        synchronized (lines) {
            return new ArrayList<>(lines);
        }
    }

    /** Number of lines ever logged, to see whether anything new arrived. */
    public static long count() {
        synchronized (lines) {
            return total;
        }
    }

    public static void clear() {
        synchronized (lines) {
            lines.clear();
        }
    }
}

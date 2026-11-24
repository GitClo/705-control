package sk.sochan.control705.radiotest;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import sk.sochan.control705.civ.CivFrame;
import sk.sochan.control705.civ.FrameSplitter;
import sk.sochan.control705.civ.Hex;
import sk.sochan.control705.lan.ConnectionSettings;
import sk.sochan.control705.lan.LanConnection;
import sk.sochan.control705.lan.SocketBinder;
import sk.sochan.control705.log.DiagLog;
import sk.sochan.control705.radio.Commands;

/**
 * The radio test's own connection: raw CI-V, none of the app's logic, and
 * a log of everything sent and received. All methods block; call them from
 * a worker thread.
 */
final class RadioTestSession {

    interface Output {
        void line(String line);
    }

    private static final int CONNECT_WAIT_MS = 20000;
    private static final int RECONNECT_EVERY_MS = 5000;
    /** A radio that broadcasts meters would flood the log. */
    private static final int RX_LINES_PER_SECOND = 40;

    private final ConnectionSettings settings;
    private final SocketBinder binder;
    private final Output out;
    private final long start = System.currentTimeMillis();
    private final StringBuilder text = new StringBuilder();
    private final FrameSplitter splitter = new FrameSplitter();

    /** Frames received since the last command went out; guarded by itself. */
    private final List<CivFrame> received = new ArrayList<>();
    /** The answer the last ask() found; guarded by "received". */
    private CivFrame answer;
    private int scopeFrames;
    private long audioBytes;
    private long rxSecond;
    private int rxLinesThisSecond;
    private int rxLinesDropped;

    private LanConnection link;
    private volatile boolean ready;
    private volatile String linkError;
    private volatile boolean stopped;
    private volatile int civAddress = 0xa4;

    RadioTestSession(ConnectionSettings settings, SocketBinder binder, Output out) {
        this.settings = settings;
        this.binder = binder;
        this.out = out;
        DiagLog.setTap(new DiagLog.Sink() {
            @Override
            public void log(String tag, String message) {
                RadioTestSession.this.log("proto/" + tag, message);
            }
        });
    }

    String text() {
        synchronized (text) {
            return text.toString();
        }
    }

    boolean isReady() {
        return ready;
    }

    void log(String tag, String message) {
        long ms = System.currentTimeMillis() - start;
        String line = String.format(Locale.US, "%8.3f %-10s %s", ms / 1000.0, tag, message);
        synchronized (text) {
            text.append(line).append('\n');
        }
        out.line(line);
    }

    void note(String message) {
        log("note", message);
    }

    // ------------------------------------------------------------------
    // Connection

    boolean connect() {
        closeLink();
        ready = false;
        linkError = null;
        log("link", "connecting to " + settings.host + ":" + settings.controlPort + " as " + settings.username);
        long t0 = System.currentTimeMillis();
        LanConnection l = new LanConnection(settings, binder, new LanConnection.Listener() {
            @Override
            public void onProgress(String message) {
                log("link", "status: " + message);
            }

            @Override
            public void onFailed(String message, boolean retry) {
                ready = false;
                linkError = message;
                log("link", "error: " + message + (retry ? " (retry may help)" : ""));
            }

            @Override
            public void onReady(String radioName, int address) {
                civAddress = address;
                ready = true;
                log("link", String.format(Locale.US, "CI-V ready: %s, address %02x", radioName, address));
            }

            @Override
            public void onCivData(byte[] data) {
                received(data);
            }

            @Override
            public void onRxAudio(byte[] pcm) {
                synchronized (received) {
                    audioBytes += pcm.length;
                }
            }
        });
        synchronized (this) {
            link = l;
        }
        l.open();
        while (!ready && linkError == null && !stopped && System.currentTimeMillis() - t0 < CONNECT_WAIT_MS) {
            sleep(100);
        }
        long ms = System.currentTimeMillis() - t0;
        if (ready) {
            log("link", "connected in " + ms + " ms");
        } else {
            log("link", "not connected after " + ms + " ms: " + (linkError != null ? linkError : "timeout"));
        }
        return ready;
    }

    void closeLink() {
        LanConnection l;
        synchronized (this) {
            l = link;
            link = null;
        }
        if (l != null) {
            ready = false;
            l.close();
            log("link", "closed");
        }
    }

    void stop() {
        stopped = true;
        closeLink();
        DiagLog.setTap(null);
    }

    void stats() {
        LanConnection l;
        synchronized (this) {
            l = link;
        }
        String s = l != null ? l.stats().trim().replace("\n", " | ") : "no link";
        synchronized (received) {
            log("stats", s + " | rx audio " + audioBytes + " B, scope frames " + scopeFrames
                    + ", rx lines not logged " + rxLinesDropped);
        }
    }

    // ------------------------------------------------------------------
    // CI-V

    private void received(byte[] data) {
        for (CivFrame f : splitter.feed(data)) {
            boolean scope = f.command() == Commands.SCOPE && f.sub() == Commands.SCOPE_DATA;
            boolean logIt;
            synchronized (received) {
                received.add(f);
                if (scope) {
                    scopeFrames++; // counted in stats(), it would flood the log
                }
                logIt = !scope && rxLineAllowed();
            }
            if (logIt) {
                log("rx", kind(f) + f);
            }
        }
    }

    /** Called with "received" locked. */
    private boolean rxLineAllowed() {
        long second = System.currentTimeMillis() / 1000;
        if (second != rxSecond) {
            rxSecond = second;
            rxLinesThisSecond = 0;
        }
        if (++rxLinesThisSecond <= RX_LINES_PER_SECOND) {
            return true;
        }
        rxLinesDropped++;
        return false;
    }

    private static String kind(CivFrame f) {
        if (f.isEcho()) {
            return "echo ";
        }
        if (f.isNg()) {
            return "NG ";
        }
        if (f.isOk()) {
            return "OK ";
        }
        if (f.isBroadcast()) {
            return "broadcast ";
        }
        return "";
    }

    byte[] frame(String body) {
        return CivFrame.build(civAddress, Hex.parse(body));
    }

    /** Sends one command ("25 00") and waits for its answer. Returns a one-word result. */
    String ask(String body, int waitMs) {
        return send(frame(body), waitMs);
    }

    /**
     * Like ask() for a command with a sub command; returns the data after
     * both ("02 55" for 14 0a), or null without an answer.
     */
    String askData(String body, int waitMs) {
        if (!"answer".equals(ask(body, waitMs))) {
            return null;
        }
        synchronized (received) {
            return Hex.of(answer.bytes(), answer.offset(2), answer.bodyLength() - 2);
        }
    }

    /** Sends a frame as given and waits for its answer: answer, OK, NG, echo, nothing or down. */
    String send(byte[] frame, int waitMs) {
        synchronized (received) {
            received.clear();
        }
        String sent = Hex.of(frame);
        LanConnection l;
        synchronized (this) {
            l = link;
        }
        if (l == null || !ready) {
            log("tx", sent + " not sent, link down");
            return "down";
        }
        log("tx", sent);
        long t0 = System.currentTimeMillis();
        l.sendCiv(frame);
        // The command byte comes after the preamble and the two addresses
        int at = 0;
        while (at < frame.length && (frame[at] & 0xff) == CivFrame.PREAMBLE) {
            at++;
        }
        int command = at + 2 < frame.length ? frame[at + 2] & 0xff : -1;
        String result = "nothing";
        while (System.currentTimeMillis() - t0 < waitMs) {
            result = result(command);
            if (!result.equals("nothing") && !result.equals("echo")) {
                break;
            }
            sleep(10);
        }
        log("result", sent + " -> " + result + " (" + (System.currentTimeMillis() - t0) + " ms)");
        return result;
    }

    private String result(int command) {
        boolean echo = false;
        synchronized (received) {
            for (CivFrame f : received) {
                if (f.isEcho()) {
                    echo = true;
                } else if (f.to() == CivFrame.CONTROLLER) {
                    if (f.isNg()) {
                        return "NG";
                    }
                    if (f.isOk()) {
                        return "OK";
                    }
                    boolean scopeData = f.command() == Commands.SCOPE && f.sub() == Commands.SCOPE_DATA;
                    if (f.command() == command && !scopeData) {
                        answer = f;
                        return "answer";
                    }
                }
            }
        }
        return echo ? "echo" : "nothing";
    }

    /** Reads every command in the list of "name: body" lines. */
    void askAll(String[] commands) {
        for (String c : commands) {
            if (stopped) {
                return;
            }
            int colon = c.indexOf(':');
            log("ask", c.substring(0, colon));
            ask(c.substring(colon + 1).trim(), 600);
        }
    }

    /**
     * Watches the radio for a while: reads the frequency every 2 s,
     * reconnects when the link drops, logs the stream counters.
     */
    void watch(int seconds) {
        log("watch", "watching for " + seconds + " s");
        long end = System.currentTimeMillis() + seconds * 1000L;
        long nextConnect = 0;
        long nextStats = 0;
        while (!stopped && System.currentTimeMillis() < end) {
            long now = System.currentTimeMillis();
            if (ready) {
                ask("25 00", 1000);
            } else if (now >= nextConnect) {
                connect();
                nextConnect = System.currentTimeMillis() + RECONNECT_EVERY_MS;
            }
            if (now >= nextStats) {
                stats();
                nextStats = now + 5000;
            }
            sleep(2000);
        }
        stats();
        log("watch", "done");
    }

    static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

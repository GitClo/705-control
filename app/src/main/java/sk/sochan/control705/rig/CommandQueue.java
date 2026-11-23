package sk.sochan.control705.rig;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import sk.sochan.control705.civ.CivFrame;

/**
 * Commands waiting to go to the radio. One is in flight at a time, so an
 * OK or NG can be pinned on the command that caused it.
 *
 * Order: urgent (PTT, power), diagnostics probes, settings, reads.
 * Settings and reads are keyed: a newer value replaces a pending one.
 * Used from the rig thread only.
 */
final class CommandQueue {

    private static final int REPLY_TIMEOUT_MS = 300;
    /** What the radio reports for a setting is ignored this long after we changed it. */
    private static final int HOLD_MS = 800;

    private final ArrayDeque<Command> urgent = new ArrayDeque<>();
    private final ArrayDeque<Command> probes = new ArrayDeque<>();
    private final LinkedHashMap<String, Command> sets = new LinkedHashMap<>();
    private final LinkedHashMap<String, Command> reads = new LinkedHashMap<>();
    private final HashMap<String, Long> setAt = new HashMap<>();

    private Command inFlight;
    private long inFlightSince;

    void read(String key, byte[] body) {
        if (!reads.containsKey(key) && !sets.containsKey(key)) {
            reads.put(key, new Command(key, body, false, null));
        }
    }

    void set(String key, byte[] body, long now) {
        sets.remove(key); // the newest value goes to the back
        sets.put(key, new Command(key, body, true, null));
        reads.remove(key);
        setAt.put(key, now);
    }

    void urgent(String key, byte[] body) {
        urgent.addLast(new Command(key, body, true, null));
    }

    void probe(String key, byte[] body, Rig.ProbeCallback callback) {
        probes.addLast(new Command(key, body, false, callback));
    }

    /** The command in flight if its answer is overdue; it's dropped. */
    Command takeTimedOut(long now) {
        if (inFlight != null && now - inFlightSince >= REPLY_TIMEOUT_MS) {
            return takeInFlight();
        }
        return null;
    }

    /** The next command to send, or null if one is still in flight or nothing waits. */
    Command next(long now) {
        if (inFlight != null) {
            return null;
        }
        Command c = urgent.pollFirst();
        if (c == null) {
            c = probes.pollFirst();
        }
        if (c == null) {
            c = pollFirst(!sets.isEmpty() ? sets : reads);
        }
        if (c != null) {
            inFlight = c;
            inFlightSince = now;
        }
        return c;
    }

    /** The command this frame answers (OK, NG or its data), or null. */
    Command takeAnswered(CivFrame f) {
        if (inFlight == null || f.isBroadcast()) {
            return null;
        }
        if (f.isOk() || f.isNg() || inFlight.isAnsweredBy(f)) {
            return takeInFlight();
        }
        return null;
    }

    boolean recentlySet(String key, long now) {
        Long t = setAt.get(key);
        return t != null && now - t < HOLD_MS;
    }

    /** Lets polling bring back the radio's real value, e.g. after a refused set. */
    void forgetSet(String key) {
        setAt.remove(key);
    }

    /** Drops everything waiting (the radio went to standby). */
    void clear() {
        sets.clear();
        reads.clear();
    }

    private Command takeInFlight() {
        Command c = inFlight;
        inFlight = null;
        return c;
    }

    private static Command pollFirst(LinkedHashMap<String, Command> queue) {
        Iterator<Map.Entry<String, Command>> it = queue.entrySet().iterator();
        if (!it.hasNext()) {
            return null;
        }
        Command c = it.next().getValue();
        it.remove();
        return c;
    }
}

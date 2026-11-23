package sk.sochan.control705.lan;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Watches the radio's sequence numbers and keeps a list of the ones that
 * never arrived, to be asked for again (docs/PROTOCOL.md 1.3).
 */
final class MissingPackets {

    private static final int REMEMBER = 500;
    private static final int MAX_MISSING = 50;
    private static final int MAX_ASKS = 4;

    private final TreeSet<Integer> seen = new TreeSet<>();
    /** Missing sequence number → how often we asked for it. */
    private final TreeMap<Integer, Integer> missing = new TreeMap<>();

    void received(int seq) {
        if (seen.isEmpty()) {
            seen.add(seq);
            return;
        }
        if (seq < seen.first() || seq - seen.last() > MAX_MISSING) {
            // The counter wrapped or the radio restarted it
            reset();
            seen.add(seq);
            return;
        }
        if (seen.contains(seq)) {
            missing.remove(seq); // a packet we asked for again
            return;
        }
        for (int s = seen.last() + 1; s < seq; s++) {
            if (!missing.containsKey(s)) {
                missing.put(s, 0);
            }
            seen.add(s);
        }
        seen.add(seq);
        while (seen.size() > REMEMBER) {
            seen.pollFirst();
        }
    }

    /**
     * The numbers to ask for now. Each is asked for a few times, then given
     * up; with too many gaps everything is forgotten.
     */
    List<Integer> toAskFor() {
        List<Integer> ask = new ArrayList<>();
        if (missing.size() > MAX_MISSING) {
            reset();
            return ask;
        }
        Iterator<Map.Entry<Integer, Integer>> it = missing.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Integer> e = it.next();
            if (e.getValue() < MAX_ASKS) {
                ask.add(e.getKey());
                e.setValue(e.getValue() + 1);
            } else {
                it.remove();
            }
        }
        return ask;
    }

    private void reset() {
        seen.clear();
        missing.clear();
    }
}

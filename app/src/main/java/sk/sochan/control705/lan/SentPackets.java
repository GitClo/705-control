package sk.sochan.control705.lan;

import java.util.TreeMap;

/** The last tracked packets we sent, kept so the radio can ask for them again. */
final class SentPackets {

    private static final int KEEP = 500;

    private final TreeMap<Integer, byte[]> packets = new TreeMap<>();
    private int nextSeq = 1;

    /** Numbers the packet, remembers it and returns it ready to send. */
    byte[] add(byte[] p) {
        if (nextSeq == 0) {
            packets.clear(); // the 16 bit counter wrapped
        }
        Packets.setSeq(p, nextSeq);
        packets.put(nextSeq, p);
        if (packets.size() > KEEP) {
            packets.remove(packets.firstKey());
        }
        nextSeq = (nextSeq + 1) & 0xffff;
        return p;
    }

    /** The packet with this number, or null if we no longer have it. */
    byte[] get(int seq) {
        return packets.get(seq);
    }
}

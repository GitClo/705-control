package sk.sochan.control705.lan;

/** Packet sizes, types and the packets every stream uses (docs/PROTOCOL.md 1.1–1.4). */
final class Packets {

    // Sizes that identify a packet
    static final int CONTROL_SIZE = 0x10;
    static final int PING_SIZE = 0x15;
    static final int OPEN_CLOSE_SIZE = 0x16;
    static final int TOKEN_SIZE = 0x40;
    static final int STATUS_SIZE = 0x50;
    static final int LOGIN_REPLY_SIZE = 0x60;
    static final int LOGIN_SIZE = 0x80;
    static final int CONN_INFO_SIZE = 0x90;
    static final int CAPABILITIES_SIZE = 0x42;
    static final int RADIO_RECORD_SIZE = 0x66;
    static final int CIV_HEADER_SIZE = 0x15;
    static final int AUDIO_HEADER_SIZE = 0x18;

    // Control packet types
    static final int DATA = 0x00;   // a bare 16 byte one is the idle packet
    static final int RETRANSMIT = 0x01;
    static final int ARE_YOU_THERE = 0x03;
    static final int I_AM_HERE = 0x04;
    static final int DISCONNECT = 0x05;
    static final int ARE_YOU_READY = 0x06; // the radio's "I am ready" has the same type
    static final int PING = 0x07;

    private Packets() {
    }

    static int length(byte[] p) {
        return Wire.u32(p, 0x00);
    }

    static int type(byte[] p) {
        return Wire.u16(p, 0x04);
    }

    static int seq(byte[] p) {
        return Wire.u16(p, 0x06);
    }

    static int senderId(byte[] p) {
        return Wire.u32(p, 0x08);
    }

    /** New packet with the common header; seq is filled in when it's sent. */
    static byte[] create(int size, int type, int myId, int radioId) {
        byte[] p = new byte[size];
        Wire.put32(p, 0x00, size);
        Wire.put16(p, 0x04, type);
        Wire.put32(p, 0x08, myId);
        Wire.put32(p, 0x0c, radioId);
        return p;
    }

    static void setSeq(byte[] p, int seq) {
        Wire.put16(p, 0x06, seq);
    }

    static byte[] control(int type, int seq, int myId, int radioId) {
        byte[] p = create(CONTROL_SIZE, type, myId, radioId);
        setSeq(p, seq);
        return p;
    }

    static boolean isPingRequest(byte[] p) {
        return p[0x10] == 0x00;
    }

    static byte[] pingRequest(int seq, int myId, int radioId, int time) {
        byte[] p = create(PING_SIZE, PING, myId, radioId);
        setSeq(p, seq);
        Wire.put32(p, 0x11, time);
        return p;
    }

    /** Answer to the radio's ping: same seq and time, reply flag set. */
    static byte[] pingReply(byte[] request, int myId, int radioId) {
        byte[] p = create(PING_SIZE, PING, myId, radioId);
        setSeq(p, seq(request));
        p[0x10] = 0x01;
        System.arraycopy(request, 0x11, p, 0x11, 4);
        return p;
    }

    /** Retransmit request for several packets: each sequence number twice. */
    static byte[] retransmitRequest(Iterable<Integer> seqs, int count, int myId, int radioId) {
        byte[] p = create(CONTROL_SIZE + count * 4, RETRANSMIT, myId, radioId);
        int off = CONTROL_SIZE;
        for (int s : seqs) {
            Wire.put16(p, off, s);
            Wire.put16(p, off + 2, s);
            off += 4;
        }
        return p;
    }
}

package sk.sochan.control705.lan;

import java.util.Arrays;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;

import sk.sochan.control705.log.DiagLog;

/** The CI-V stream (docs/PROTOCOL.md 1.6). */
final class CivSession extends UdpSession {

    interface Listener {
        void onCivReady();

        void onCivData(byte[] data);
    }

    private static final int OPEN_REPEAT_MS = 100;
    /** No CI-V data for this long: ask the radio to open the stream again. */
    private static final int DATA_WATCHDOG_MS = 2000;

    private final Listener listener;
    private int civSeq;
    private boolean ready;
    private long lastDataAt;
    private ScheduledFuture<?> opening;

    volatile long framesIn;
    volatile long framesOut;

    CivSession(ScheduledExecutorService loop, Listener listener) {
        super("civ", loop, true);
        this.listener = listener;
    }

    @Override
    protected void onRadioReady() {
        DiagLog.i(name, "CI-V stream ready, opening");
        lastDataAt = System.currentTimeMillis();
        keepOpening();
        if (!ready) {
            ready = true;
            every(DATA_WATCHDOG_MS / 4, new Runnable() {
                @Override
                public void run() {
                    if (System.currentTimeMillis() - lastDataAt > DATA_WATCHDOG_MS) {
                        keepOpening();
                    }
                }
            });
            listener.onCivReady();
        }
    }

    @Override
    protected void beforeClose() {
        sendOpenClose(false);
    }

    @Override
    protected void onPacket(byte[] p) {
        if (p.length <= Packets.CIV_HEADER_SIZE) {
            return;
        }
        int dataLength = Wire.u16(p, 0x11);
        if (Packets.CIV_HEADER_SIZE + dataLength != Packets.length(p)) {
            return;
        }
        if (framesIn == 0) {
            DiagLog.i(name, "first CI-V data: " + hex(p, Packets.CIV_HEADER_SIZE, 16));
        }
        framesIn++;
        lastDataAt = System.currentTimeMillis();
        stopOpening();
        listener.onCivData(Arrays.copyOfRange(p, Packets.CIV_HEADER_SIZE, p.length));
    }

    /** Event loop. */
    void sendFrame(byte[] frame) {
        byte[] p = Packets.create(Packets.CIV_HEADER_SIZE + frame.length, Packets.DATA, myId, radioId);
        p[0x10] = (byte) 0xc1;
        Wire.put16(p, 0x11, frame.length);
        Wire.put16be(p, 0x13, nextCivSeq());
        System.arraycopy(frame, 0, p, Packets.CIV_HEADER_SIZE, frame.length);
        sendTracked(p);
        framesOut++;
    }

    /** Sends "open" now and every 100 ms until data arrives. */
    private void keepOpening() {
        sendOpenClose(true);
        if (opening == null) {
            opening = every(OPEN_REPEAT_MS, new Runnable() {
                @Override
                public void run() {
                    sendOpenClose(true);
                }
            });
        }
    }

    private void stopOpening() {
        if (opening != null) {
            opening.cancel(false);
            opening = null;
        }
    }

    private void sendOpenClose(boolean open) {
        byte[] p = Packets.create(Packets.OPEN_CLOSE_SIZE, Packets.DATA, myId, radioId);
        Wire.put16(p, 0x10, 0x01c0);
        Wire.put16be(p, 0x13, nextCivSeq());
        p[0x15] = (byte) (open ? 0x04 : 0x00);
        sendTracked(p);
    }

    private int nextCivSeq() {
        int s = civSeq;
        civSeq = (civSeq + 1) & 0xffff;
        return s;
    }

    private static String hex(byte[] p, int from, int count) {
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < Math.min(p.length, from + count); i++) {
            sb.append(String.format("%02x ", p[i] & 0xff));
        }
        return sb.toString().trim();
    }
}

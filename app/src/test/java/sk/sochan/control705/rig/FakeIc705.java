package sk.sochan.control705.rig;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import sk.sochan.control705.civ.Bcd;
import sk.sochan.control705.civ.CivFrame;
import sk.sochan.control705.civ.Hex;

/**
 * Answers like the IC-705 did in the radio test logs (docs/PROTOCOL.md 2.2):
 * echoes everything, refuses filter width and PBT in FM and the tuner
 * without an AH-705, refuses everything in standby, reports PTT on also
 * where it doesn't transmit, and ignores everything after a session that
 * wasn't logged out.
 */
final class FakeIc705 implements Rig.Sender {

    volatile boolean standby;
    volatile boolean fm;
    /** The radio won't transmit here (WFM, out of band). */
    volatile boolean txBlocked;
    /** Ignores everything we send, echo included (a session that wasn't logged out). */
    volatile boolean deaf;
    /** Answers without echoing, like wfweb's virtual rig. */
    volatile boolean noEcho;
    /** Someone transmits here: the squelch opens when tuned to it. */
    volatile long busyHz;
    /** What the band stacking register gives back on a recall. */
    volatile long bandStackHz = 433500000;
    volatile int frames;

    private Rig rig;
    private boolean ptt;
    private volatile long frequency = 14074000;
    private final ExecutorService wire = Executors.newSingleThreadExecutor();

    void attach(Rig rig) {
        this.rig = rig;
    }

    @Override
    public void sendCiv(final byte[] frame) {
        frames++;
        wire.execute(new Runnable() {
            @Override
            public void run() {
                reply(CivFrame.parse(frame));
            }
        });
    }

    private void reply(CivFrame f) {
        if (deaf) {
            return;
        }
        if (!noEcho) {
            rig.onCivData(f.bytes()); // echo
        }
        int cmd = f.command();
        int sub = f.sub();
        if (standby) {
            if (cmd == 0x18 && sub == 0x01) {
                standby = false;
                send("fb");
            } else {
                send("fa");
            }
            return;
        }
        if (cmd == 0x18 && sub == 0x00) {
            standby = true;
            send("fb");
            return;
        }
        boolean refusedInFm = cmd == 0x1a && sub == 0x03 || cmd == 0x14 && (sub == 0x07 || sub == 0x08);
        if (fm && refusedInFm || cmd == 0x1c && sub == 0x01) {
            send("fa");
            return;
        }
        if (cmd == 0x1c && sub == 0x00) {
            if (f.bodyLength() > 2) {
                ptt = f.at(2) != 0;
                send("fb");
            } else {
                send("1c 00 " + (ptt ? "01" : "00"));
            }
            return;
        }
        if (cmd == 0x15 && (sub == 0x11 || sub == 0x16)) {
            boolean tx = ptt && !txBlocked;
            send(Hex.of(new byte[]{0x15, (byte) sub}) + (tx ? " 00 38" : " 00 00"));
            return;
        }
        if (cmd == 0x15 && sub == 0x01) {
            send("15 01 " + (busyHz > 0 && frequency == busyHz ? "01" : "00"));
            return;
        }
        if (cmd == 0x25 && f.bodyLength() == 2) {
            send(Hex.of(Hex.concat(Hex.bytes(0x25, sub), Bcd.encodeLE(frequency, 5))));
            return;
        }
        if (cmd == 0x1a && sub == 0x01 && f.bodyLength() == 4) {
            // Band recall: register, frequency, mode FM, filter 1
            send("1a 01 " + Hex.of(f.bytes(), f.offset(2), 2) + " "
                    + Hex.of(Bcd.encodeLE(bandStackHz, 5)) + " 05 01");
            return;
        }
        if (cmd == 0x05) {
            frequency = Bcd.decodeLE(f.bytes(), f.offset(1), 5);
        }
        if (f.bodyLength() == 1 || f.bodyLength() == 2 || cmd == 0x27 && f.bodyLength() == 3) {
            // A read: answer with a plausible value
            send(Hex.of(f.bytes(), f.offset(0), f.bodyLength()) + " 00 50");
        } else {
            send("fb");
        }
    }

    private void send(String body) {
        rig.onCivData(Hex.concat(Hex.concat(Hex.bytes(0xfe, 0xfe, 0xe0, 0xa4), Hex.parse(body)), Hex.bytes(0xfd)));
    }
}

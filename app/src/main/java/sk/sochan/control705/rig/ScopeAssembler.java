package sk.sochan.control705.rig;

import java.io.ByteArrayOutputStream;

import sk.sochan.control705.civ.Bcd;
import sk.sochan.control705.civ.CivFrame;

/**
 * Puts scope sweeps (CI-V 27 00) together.
 *
 * Over LAN the IC-705 sends a whole sweep in one frame, "part 1 of 1",
 * pixels right after the header. Over USB a sweep comes in numbered parts:
 * part 1 carries the header, the others the pixels. Both work.
 */
final class ScopeAssembler {

    interface Listener {
        /** Pixel heights 0..160 and the frequencies of the first and last pixel. */
        void onSweep(byte[] pixels, long startHz, long endHz, int mode, boolean outOfRange);
    }

    // Body: 27 00 00 <part> <parts> <mode> <f1 5 bytes> <f2 5 bytes> <out of range>
    private static final int PART = 3;
    private static final int PARTS = 4;
    private static final int MODE = 5;
    private static final int F1 = 6;
    private static final int F2 = 11;
    private static final int OUT_OF_RANGE = 16;
    private static final int HEADER = 17;
    private static final int CENTER_MODE = 0;

    private final Listener listener;
    private final ByteArrayOutputStream pixels = new ByteArrayOutputStream(512);
    private int parts;
    private int mode;
    private long startHz;
    private long endHz;
    private boolean collecting;

    ScopeAssembler(Listener listener) {
        this.listener = listener;
    }

    void feed(CivFrame f) {
        int n = f.bodyLength();
        if (n < PARTS + 1) {
            return;
        }
        int part = Bcd.decodeByte(f.at(PART));
        if (part == 1) {
            startSweep(f, n);
        } else if (collecting) {
            pixels.write(f.bytes(), f.offset(PARTS + 1), n - PARTS - 1);
            if (part >= parts) {
                finish();
            }
        }
    }

    private void startSweep(CivFrame f, int n) {
        if (n < HEADER) {
            return;
        }
        parts = Bcd.decodeByte(f.at(PARTS));
        mode = f.at(MODE);
        long f1 = Bcd.decodeLE(f.bytes(), f.offset(F1), 5);
        long f2 = Bcd.decodeLE(f.bytes(), f.offset(F2), 5);
        if (mode == CENTER_MODE) {
            // Centre frequency and half span
            startHz = f1 - f2;
            endHz = f1 + f2;
        } else {
            startHz = f1;
            endHz = f2;
        }
        pixels.reset();
        if (f.at(OUT_OF_RANGE) != 0) {
            collecting = false;
            listener.onSweep(new byte[0], startHz, endHz, mode, true);
            return;
        }
        collecting = true;
        if (n > HEADER) {
            pixels.write(f.bytes(), f.offset(HEADER), n - HEADER);
        }
        if (parts <= 1) {
            finish();
        }
    }

    private void finish() {
        collecting = false;
        if (pixels.size() > 0) {
            listener.onSweep(pixels.toByteArray(), startHz, endHz, mode, false);
        }
    }
}

package sk.sochan.control705.rig;

import java.util.HashSet;
import java.util.Set;

/**
 * Software scan: steps through the channels of a range and stops where the
 * squelch opens. On a busy channel it waits until the squelch has been
 * closed for a while, then moves on. With "voice only" a channel that shows
 * no voice soon (a carrier, a tone, data, noise) is skipped and left out
 * for the rest of the scan.
 *
 * Measured on the IC-705: the squelch opens 80..100 ms after tuning to a
 * carrier and closes 90..150 ms after tuning away; an S9+ carrier did not
 * open the channels next to it.
 *
 * Plain logic driven by tick(); Rig calls it under its lock.
 */
final class Scanner {

    /** What the scanner needs from the radio. */
    interface Radio {
        void tune(long hz);

        /** Asks for the squelch state; the answer lands in RigState.squelchOpen. */
        void readSquelch();
    }

    /** Time for the squelch to open after tuning. */
    static final int SETTLE_MS = 110;
    /** No answer to the squelch read: take it as closed and move on. */
    static final int ANSWER_MS = 300;
    /** While holding, how often to look at the squelch. */
    static final int HOLD_CHECK_MS = 250;
    /** Squelch closed this long while holding: the QSO is over, go on. */
    static final int RESUME_MS = 2000;
    /**
     * Voice only: no voice this long on an open squelch: skip the channel.
     * 2 s skipped a weak voice signal on air (the model misses parts of
     * noisy FM speech, and the scan may land in a pause); a carrier costs
     * this once, then it is locked out.
     */
    static final int NO_VOICE_MS = 5000;

    private enum Phase { SETTLE, CHECK, HOLD }

    private final Radio radio;
    private final long fromHz;
    private final long toHz;
    private final long stepHz;
    private final boolean voiceOnly;
    private final Set<Long> lockedOut = new HashSet<>();

    private long channel;
    private Phase phase;
    private long phaseAt;
    private long lastCheckAt;
    private long closedSince;
    private boolean voiceHeard;

    Scanner(Radio radio, long fromHz, long toHz, long stepHz, boolean voiceOnly, long startHz, long now) {
        this.radio = radio;
        this.fromHz = fromHz;
        this.toHz = toHz;
        this.stepHz = stepHz;
        this.voiceOnly = voiceOnly;
        long n = Math.max(0, (startHz - fromHz + stepHz / 2) / stepHz);
        tune(Math.min(toHz, fromHz + n * stepHz), now);
    }

    boolean holding() {
        return phase == Phase.HOLD;
    }

    long channel() {
        return channel;
    }

    /** The receive audio has voice in it (from the voice detector). */
    void voice(boolean on) {
        if (on && phase == Phase.HOLD) {
            voiceHeard = true;
        }
    }

    /** Called every few ms. Returns a line for the log when something happened, else null. */
    String tick(long now, RigState s) {
        switch (phase) {
            case SETTLE:
                if (now - phaseAt >= SETTLE_MS) {
                    s.squelchOpen = RigState.UNKNOWN;
                    radio.readSquelch();
                    enter(Phase.CHECK, now);
                }
                return null;
            case CHECK:
                if (s.squelchOpen == RigState.YES) {
                    enter(Phase.HOLD, now);
                    lastCheckAt = now;
                    closedSince = 0;
                    voiceHeard = false;
                    return "hold on " + channel;
                }
                if (s.squelchOpen == RigState.NO || now - phaseAt > ANSWER_MS) {
                    next(now);
                }
                return null;
            default:
                return hold(now, s);
        }
    }

    private String hold(long now, RigState s) {
        if (now - lastCheckAt >= HOLD_CHECK_MS) {
            radio.readSquelch();
            lastCheckAt = now;
        }
        if (s.squelchOpen == RigState.NO) {
            if (closedSince == 0) {
                closedSince = now;
            }
        } else if (s.squelchOpen == RigState.YES) {
            closedSince = 0;
        }
        if (closedSince > 0 && now - closedSince >= RESUME_MS) {
            next(now);
            return "resume";
        }
        if (voiceOnly && !voiceHeard && now - phaseAt >= NO_VOICE_MS) {
            long skipped = channel;
            lockedOut.add(skipped);
            next(now);
            return "no voice on " + skipped + ", skipped for this scan";
        }
        return null;
    }

    /** The next channel up that isn't locked out, wrapping at the end of the range. */
    private void next(long now) {
        int channels = (int) ((toHz - fromHz) / stepHz) + 1;
        long hz = channel;
        for (int i = 0; i < channels; i++) {
            hz += stepHz;
            if (hz > toHz) {
                hz = fromHz;
            }
            if (!lockedOut.contains(hz)) {
                break;
            }
        }
        tune(hz, now);
    }

    private void tune(long hz, long now) {
        channel = hz;
        radio.tune(hz);
        enter(Phase.SETTLE, now);
    }

    private void enter(Phase p, long now) {
        phase = p;
        phaseAt = now;
    }
}

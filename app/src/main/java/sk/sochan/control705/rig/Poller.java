package sk.sochan.control705.rig;

import sk.sochan.control705.radio.Commands;
import sk.sochan.control705.radio.Function;
import sk.sochan.control705.radio.Level;

/**
 * What to read from the radio and how often. Fast: meters. Slow: VFO and
 * TX state. Settings: a few at a time, in case someone turns a knob on
 * the radio itself.
 */
final class Poller {

    static final int FAST_MS = 150;
    static final int SLOW_MS = 1000;
    static final int SETTINGS_MS = 2500;

    private static final int SETTINGS_PER_ROUND = 6;
    /** A tuner may be plugged in later: look for one every this many slow rounds. */
    private static final int TUNER_CHECK_ROUNDS = 20;
    /** The position changes slowly: every this many settings rounds (~10 s). */
    private static final int GPS_ROUNDS = 4;

    private final CommandQueue queue;
    private int fastRound;
    private int slowRound;
    private int nextSetting;
    private int settingsRound;

    Poller(CommandQueue queue) {
        this.queue = queue;
    }

    /** Everything, after connecting or switching on. */
    void readAll() {
        readVfo();
        queue.read(Keys.SPLIT, Commands.read(Commands.SPLIT));
        queue.read(Keys.ATTENUATOR, Commands.read(Commands.ATTENUATOR));
        queue.read(Keys.FILTER_WIDTH, Commands.read(Commands.SETTINGS, Commands.FILTER_WIDTH));
        readRepeater();
        readPttState();
        queue.read(Keys.TUNER, Commands.read(Commands.TX, Commands.TUNER));
        for (Function f : Function.values()) {
            readFunction(f);
        }
        for (Level l : Level.values()) {
            readLevel(l);
        }
        int[] scope = {Commands.SCOPE_ON, Commands.SCOPE_MODE, Commands.SCOPE_SPAN, Commands.SCOPE_REF,
                Commands.SCOPE_SPEED, Commands.SCOPE_HOLD};
        for (int setting : scope) {
            queue.read(Keys.scope(setting), Commands.readScope(setting));
        }
        readMeter(Commands.VD);
        readGps();
    }

    void fast(RigState s) {
        fastRound++;
        if (s.pttRequested || s.pttOn) {
            readPttState();
            // Po and Id show whether the radio really transmits; SWR and ALC take turns
            readMeter(Commands.PO);
            readMeter(Commands.ID);
            readMeter(fastRound % 2 == 0 ? Commands.SWR : Commands.ALC);
        } else {
            readMeter(Commands.S_METER);
            if (fastRound % 4 == 0) {
                readMeter(Commands.OVERFLOW);
            }
        }
    }

    void slow(RigState s) {
        slowRound++;
        readVfo();
        readPttState();
        queue.read(Keys.SPLIT, Commands.read(Commands.SPLIT));
        if (s.tunerAvailable != RigState.NO || slowRound % TUNER_CHECK_ROUNDS == 0) {
            queue.read(Keys.TUNER, Commands.read(Commands.TX, Commands.TUNER));
        }
    }

    /** In standby: only the frequency, to notice when the radio is switched on. */
    void heartbeat() {
        queue.read(Keys.FREQUENCY, Commands.readFrequency(false));
    }

    void settings() {
        Level[] levels = Level.values();
        Function[] functions = Function.values();
        int total = levels.length + functions.length;
        for (int i = 0; i < SETTINGS_PER_ROUND; i++) {
            int k = nextSetting++ % total;
            if (k < levels.length) {
                readLevel(levels[k]);
            } else {
                readFunction(functions[k - levels.length]);
            }
        }
        queue.read(Keys.ATTENUATOR, Commands.read(Commands.ATTENUATOR));
        queue.read(Keys.FILTER_WIDTH, Commands.read(Commands.SETTINGS, Commands.FILTER_WIDTH));
        readMeter(Commands.VD);
        readRepeater();
        if (++settingsRound % GPS_ROUNDS == 0) {
            readGps();
        }
    }

    /** After switching VFOs. */
    void readVfo() {
        queue.read(Keys.FREQUENCY, Commands.readFrequency(false));
        readOtherFrequency();
        queue.read(Keys.MODE, Commands.readMode());
        queue.read(Keys.DATA_MODE, Commands.read(Commands.SETTINGS, Commands.DATA_MODE));
    }

    void readOtherFrequency() {
        queue.read(Keys.OTHER_FREQUENCY, Commands.readFrequency(true));
    }

    private void readRepeater() {
        queue.read(Keys.DUPLEX_OFFSET, Commands.read(Commands.READ_DUPLEX_OFFSET));
        queue.read(Keys.tone(Commands.REPEATER_TONE), Commands.read(Commands.TONE, Commands.REPEATER_TONE));
        queue.read(Keys.tone(Commands.TSQL_TONE), Commands.read(Commands.TONE, Commands.TSQL_TONE));
    }

    void readPttState() {
        queue.read(Keys.PTT_STATE, Commands.read(Commands.TX, Commands.PTT));
    }

    private void readGps() {
        queue.read(Keys.GPS, Commands.read(Commands.GPS, Commands.GPS_POSITION));
    }

    private void readLevel(Level l) {
        queue.read(Keys.level(l), Commands.readLevel(l));
    }

    private void readFunction(Function f) {
        queue.read(Keys.function(f), Commands.readFunction(f));
    }

    private void readMeter(int meter) {
        queue.read(Keys.meter(meter), Commands.readMeter(meter));
    }
}

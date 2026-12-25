package sk.sochan.control705.rig;

import sk.sochan.control705.radio.Function;
import sk.sochan.control705.radio.GpsPosition;
import sk.sochan.control705.radio.Level;

/**
 * Everything we know about the radio. The rig thread owns one instance;
 * the UI gets copies from {@link Rig#snapshot()}.
 */
public final class RigState implements Cloneable {

    // Answers we learn over time
    public static final int UNKNOWN = 0;
    public static final int YES = 1;
    public static final int NO = 2;

    // Connection and power
    public String radioName = "";
    public int civAddress = 0xa4;
    /** YES: the radio answers. NO: standby, only its network side runs. */
    public int poweredOn = UNKNOWN;

    // VFO
    public long frequency;
    public long otherFrequency;
    public int mode = -1;
    /** FIL1..3 */
    public int filter = 1;
    public boolean dataMode;
    public boolean split;
    /** 0 simplex, 1 DUP−, 2 DUP+ */
    public int duplex;
    /** Hz, 0 = not known */
    public int filterWidth;
    /** Hz, -1 until the radio told us. */
    public long duplexOffset = -1;
    /** Tenths of a Hz (885 = 88.5 Hz), 0 until the radio told us. */
    public int repeaterTone;
    public int tsqlTone;

    // Transmit
    /** We asked for PTT. */
    public boolean pttRequested;
    /** The radio's PTT state. Also 1 where it refuses to transmit, so not proof of TX. */
    public boolean pttOn;
    /** Really transmitting: PTT on, and power out or TX current drawn. */
    public boolean transmitting;
    /** 0 off, 1 on, 2 tuning */
    public int tuner;
    /** Whether an external tuner (AH-705) answers. */
    public int tunerAvailable = UNKNOWN;

    /**
     * VFO, memory or call channel mode: the radio can't be asked, so this
     * is what we switched to (UNKNOWN until then).
     */
    public int channelMode = UNKNOWN;
    public static final int VFO_MODE = 1;
    public static final int MEMORY_MODE = 2;
    public static final int CALL_MODE = 3;
    /** The memory group and channel we selected. */
    public int memoryGroup;
    public int memoryChannel;

    /** From the radio's GPS; null without a fix (or a GPS switched off). */
    public GpsPosition position;

    /** YES while the squelch is open; read only while scanning. */
    public int squelchOpen = UNKNOWN;

    /** Software scan running; scanHolding: stopped on a busy channel. */
    public boolean scanning;
    public boolean scanHolding;

    // Meters, raw 0..255 (see MeterScale)
    public int sMeter;
    public boolean overflow;
    public int po;
    public int swr;
    public int alc;
    public int comp;
    public int vd;
    public int id;

    // Settings
    private int[] levels = new int[Level.values().length];
    private int[] functions = new int[Function.values().length];
    /** dB, 0 or 20 */
    public int attenuator;

    // Scope
    public boolean scopeOn = true;
    /** 0 center, 1 fixed, 2 scroll-C, 3 scroll-F */
    public int scopeMode;
    /** ± Hz */
    public int scopeSpan;
    /** 0 fast, 1 mid, 2 slow */
    public int scopeSpeed = 1;
    /** Tenths of a dB, -200..200 */
    public int scopeRef;
    public boolean scopeHold;

    // Counters for the diagnostics screen
    public long framesIn;
    public long framesOut;
    public long refusals;
    public long sweeps;

    public RigState() {
        java.util.Arrays.fill(levels, -1);
    }

    /** 0..255, -1 until the radio told us. */
    public int level(Level l) {
        return levels[l.ordinal()];
    }

    void setLevel(Level l, int value) {
        levels[l.ordinal()] = value;
    }

    public int function(Function f) {
        return functions[f.ordinal()];
    }

    public boolean isOn(Function f) {
        return functions[f.ordinal()] != 0;
    }

    void setFunction(Function f, int value) {
        functions[f.ordinal()] = value;
    }

    public RigState copy() {
        try {
            RigState c = (RigState) clone();
            c.levels = levels.clone();
            c.functions = functions.clone();
            return c;
        } catch (CloneNotSupportedException e) {
            throw new AssertionError(e);
        }
    }
}

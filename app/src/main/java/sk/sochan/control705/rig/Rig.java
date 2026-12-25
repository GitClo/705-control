package sk.sochan.control705.rig;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

import sk.sochan.control705.civ.Bcd;
import sk.sochan.control705.civ.CivFrame;
import sk.sochan.control705.civ.Hex;
import sk.sochan.control705.civ.FrameSplitter;
import sk.sochan.control705.civ.Hex;
import sk.sochan.control705.log.DiagLog;
import sk.sochan.control705.radio.Band;
import sk.sochan.control705.radio.Commands;
import sk.sochan.control705.radio.FilterWidth;
import sk.sochan.control705.radio.Function;
import sk.sochan.control705.radio.Level;
import sk.sochan.control705.radio.MemoryChannel;

/**
 * Controls the IC-705 over CI-V: sends commands one at a time, polls the
 * radio, keeps {@link RigState} up to date and tells whether the radio is
 * on and really transmitting.
 *
 * Rig is a monitor: every public method takes its lock, so it may be called
 * from any thread. Setters change the state right away (the UI shows the
 * new value at once) and queue the command for the radio.
 */
public final class Rig {

    public interface Sender {
        void sendCiv(byte[] frame);
    }

    public interface Listener {
        void onStateChanged();

        void onSweep(byte[] pixels, long startHz, long endHz, int mode, boolean outOfRange);

        /** One of the EVENT_ constants, for a short message to the user. */
        void onEvent(int event, String detail);
    }

    /** A memory channel read; called on the rig thread, channel null if it's empty. */
    public interface MemoryCallback {
        void onMemory(int group, int number, MemoryChannel channel);
    }

    /** Result of a diagnostics probe: the answer in hex, "FA" or "timeout". */
    public interface ProbeCallback {
        void onResult(String command, String result);
    }

    public static final int EVENT_TUNER_MISSING = 1;
    public static final int EVENT_TX_REFUSED = 2;
    public static final int EVENT_REFUSED = 3;
    public static final int EVENT_POWERED_OFF = 4;
    public static final int EVENT_POWERED_ON = 5;
    /**
     * The radio ignores us (nothing in the first seconds, or many commands in
     * a row unanswered later): only a new login helps.
     */
    public static final int EVENT_NOT_LISTENING = 6;

    private static final String TAG = "rig";
    private static final int SEND_CHECK_MS = 10;
    private static final int SCAN_TICK_MS = 20;
    /** PTT asked for and still no power out after this long: the radio refuses. */
    private static final int TX_CONFIRM_MS = 1200;
    /** In standby every command gets NG. The frequency read never does while the radio is on. */
    private static final int OFF_AFTER_REFUSED_HEARTBEATS = 2;
    /**
     * The IC-705 echoes every frame and answers every command, on or off.
     * After a session that wasn't logged out it may grant the streams and
     * send scope data but ignore everything we send, echo included. Once a
     * session went quiet the same way for minutes (all CI-V output stopped).
     * Echo alone isn't enough: wfweb's virtual rig answers without one.
     */
    private static final int NOT_LISTENING_MS = 3000;
    /**
     * Later in a session, short gaps are lost Wi-Fi packets and recover in
     * seconds. Counted in unanswered commands, not time, so a phone that
     * froze the app for a while doesn't count as a deaf radio. With the
     * 300 ms reply timeout this is ~12 s of waiting.
     */
    private static final int NOT_LISTENING_COMMANDS = 40;

    private final Sender sender;
    private final Listener listener;
    private final ScheduledExecutorService timer;
    private final RigState state = new RigState();
    private final CommandQueue queue = new CommandQueue();
    private final Poller poller = new Poller(queue);
    private final FrameSplitter splitter = new FrameSplitter();
    private final ScopeAssembler scope;

    private volatile RigState published = new RigState();
    private boolean changed;
    private int refusedHeartbeats;
    private long pttAt;
    private boolean txRefusedReported;
    /** The band whose stacking register we asked for, null if none pending. */
    private Band recalledBand;
    private long startedAt;
    /** An echo or answer to one of our commands came since the start. */
    private boolean heardUs;
    /** Commands in a row that timed out without echo or answer. */
    private int unanswered;
    private boolean notListeningReported;
    /** Reads the radio refused, logged once until it answers them again (FM refuses some every round). */
    private final Set<String> refusedReads = new HashSet<>();
    private MemoryCallback memoryCallback;
    /** Null unless scanning. */
    private Scanner scanner;

    public Rig(Sender sender, Listener listener) {
        this.sender = sender;
        this.listener = listener;
        this.timer = Executors.newSingleThreadScheduledExecutor(new ThreadFactory() {
            @Override
            public Thread newThread(Runnable r) {
                return new Thread(r, "rig");
            }
        });
        this.scope = new ScopeAssembler(new ScopeAssembler.Listener() {
            @Override
            public void onSweep(byte[] pixels, long startHz, long endHz, int mode, boolean outOfRange) {
                state.sweeps++;
                Rig.this.listener.onSweep(pixels, startHz, endHz, mode, outOfRange);
            }
        });
    }

    /** The state as of the last change; don't modify it. */
    public RigState snapshot() {
        return published;
    }

    /** The CI-V stream is up: read everything and start polling. */
    public synchronized void start(String radioName, int civAddress) {
        state.radioName = radioName;
        state.civAddress = civAddress;
        DiagLog.i(TAG, "start, CI-V address 0x" + Integer.toHexString(civAddress));
        startedAt = System.currentTimeMillis();
        poller.readAll();
        every(SEND_CHECK_MS, 0, new Runnable() {
            @Override
            public void run() {
                sendNext();
            }
        });
        every(Poller.FAST_MS, 300, new Runnable() {
            @Override
            public void run() {
                if (!isOff() && !scanStepping()) {
                    poller.fast(state);
                    checkTxConfirmed();
                }
            }
        });
        every(Poller.SLOW_MS, Poller.SLOW_MS, new Runnable() {
            @Override
            public void run() {
                if (isOff()) {
                    poller.heartbeat();
                } else if (!scanStepping()) {
                    poller.slow(state);
                }
                checkListening();
            }
        });
        every(Poller.SETTINGS_MS, 3000, new Runnable() {
            @Override
            public void run() {
                if (!isOff() && !scanStepping()) {
                    poller.settings();
                }
            }
        });
        every(SCAN_TICK_MS, SCAN_TICK_MS, new Runnable() {
            @Override
            public void run() {
                scanTick();
            }
        });
        stateChanged();
    }

    public void stop() {
        timer.shutdownNow();
    }

    // ------------------------------------------------------------------
    // Settings

    /** Tunes there; a running scan stops (the user took the dial). */
    public synchronized void setFrequency(long hz) {
        if (isOff()) {
            return;
        }
        if (scanner != null) {
            stopScan();
        }
        state.frequency = Math.max(Commands.MIN_HZ, Math.min(Commands.MAX_HZ, hz));
        set(Keys.FREQUENCY, Commands.setFrequency(state.frequency));
    }

    public synchronized void tuneBy(long deltaHz) {
        if (state.frequency > 0) {
            setFrequency(state.frequency + deltaHz);
        }
    }

    public synchronized void setMode(int mode) {
        if (isOff()) {
            return;
        }
        state.mode = mode;
        set(Keys.MODE, Commands.setMode(mode, state.filter));
    }

    /** FIL1..3 */
    public synchronized void setFilter(int filter) {
        if (isOff() || state.mode < 0) {
            return;
        }
        state.filter = filter;
        set(Keys.MODE, Commands.setMode(state.mode, filter));
        if (state.dataMode) {
            set(Keys.DATA_MODE, Commands.setDataMode(true, filter));
        }
    }

    public synchronized void setDataMode(boolean on) {
        if (isOff()) {
            return;
        }
        state.dataMode = on;
        set(Keys.DATA_MODE, Commands.setDataMode(on, state.filter));
    }

    public synchronized void setFilterWidth(int hz) {
        if (isOff()) {
            return;
        }
        state.filterWidth = hz;
        set(Keys.FILTER_WIDTH, Commands.setFilterWidth(FilterWidth.index(state.mode, hz)));
    }

    public synchronized void setLevel(Level level, int value) {
        if (isOff()) {
            return;
        }
        state.setLevel(level, value);
        set(Keys.level(level), Commands.setLevel(level, value));
    }

    public synchronized void setFunction(Function function, int value) {
        if (isOff()) {
            return;
        }
        state.setFunction(function, value);
        set(Keys.function(function), Commands.setFunction(function, value));
    }

    /** Switches an on/off function the other way. */
    public synchronized void toggle(Function function) {
        setFunction(function, state.isOn(function) ? 0 : 1);
    }

    public synchronized void setAttenuator(boolean on) {
        if (isOff()) {
            return;
        }
        state.attenuator = on ? 20 : 0;
        set(Keys.ATTENUATOR, Commands.setAttenuator(on));
    }

    public synchronized void setSplit(boolean on) {
        if (isOff()) {
            return;
        }
        state.split = on;
        set(Keys.SPLIT, Commands.setSplit(on));
    }

    public synchronized void setDuplexOffset(long hz) {
        if (isOff()) {
            return;
        }
        state.duplexOffset = hz;
        set(Keys.DUPLEX_OFFSET, Commands.setDuplexOffset(hz));
    }

    /** sub Commands.REPEATER_TONE or TSQL_TONE; tenths of a Hz. */
    public synchronized void setTone(int sub, int tenths) {
        if (isOff()) {
            return;
        }
        if (sub == Commands.TSQL_TONE) {
            state.tsqlTone = tenths;
        } else {
            state.repeaterTone = tenths;
        }
        set(Keys.tone(sub), Commands.setTone(sub, tenths));
    }

    /** 0 simplex, 1 DUP−, 2 DUP+ */
    public synchronized void setDuplex(int duplex) {
        if (isOff()) {
            return;
        }
        state.duplex = duplex;
        set(Keys.SPLIT, Commands.setDuplex(duplex));
    }

    public synchronized void selectVfo(boolean b) {
        set(Keys.VFO, Commands.selectVfo(b));
        poller.readVfo();
    }

    public synchronized void swapVfo() {
        set(Keys.VFO, Commands.swapVfo());
        poller.readVfo();
    }

    public synchronized void equalizeVfo() {
        set(Keys.VFO_EQUAL, Commands.equalizeVfo());
        poller.readOtherFrequency();
    }

    public synchronized void selectVfoMode() {
        state.channelMode = RigState.VFO_MODE;
        set(Keys.VFO, Hex.bytes(Commands.VFO));
        readChannel();
    }

    /** Memory channel mode on a channel; the call channels are group MemoryChannel.CALL_GROUP. */
    public synchronized void selectMemory(int group, int channel) {
        state.channelMode = group == MemoryChannel.CALL_GROUP ? RigState.CALL_MODE : RigState.MEMORY_MODE;
        state.memoryGroup = group;
        state.memoryChannel = channel;
        // Two sets, in this order: the group first, then the channel in it
        set(Keys.MEMORY_GROUP, Commands.selectMemoryGroup(group));
        set(Keys.MEMORY_CHANNEL, Commands.selectMemoryChannel(channel));
        readChannel();
    }

    /** Reads the 100 channels of a group; the answers go to callback. */
    public synchronized void readMemories(int group, MemoryCallback callback) {
        memoryCallback = callback;
        int channels = group == MemoryChannel.CALL_GROUP ? 4 : 100;
        for (int c = 0; c < channels; c++) {
            queue.read(Keys.memory(group, c), MemoryChannel.readCommand(group, c));
        }
    }

    public synchronized void storeMemory(MemoryChannel channel) {
        // Its own key: a pending set would keep the read that follows out of the queue
        set(Keys.memoryWrite(channel.group, channel.channel), channel.writeCommand());
        queue.read(Keys.memory(channel.group, channel.channel),
                MemoryChannel.readCommand(channel.group, channel.channel));
    }

    public synchronized void clearMemory(int group, int channel) {
        set(Keys.memoryWrite(group, channel), MemoryChannel.clearCommand(group, channel));
        queue.read(Keys.memory(group, channel), MemoryChannel.readCommand(group, channel));
    }

    /** After switching VFO, memory or call mode: what the radio tunes to now. */
    private void readChannel() {
        poller.readVfo();
        poller.readRepeater();
        queue.read(Keys.SPLIT, Commands.read(Commands.SPLIT));
    }

    /** Recalls the band's last frequency and mode from the radio, like its band key. */
    public synchronized void gotoBand(Band band) {
        if (band.register > 0) {
            recalledBand = band;
            set(Keys.BAND, Commands.recallBand(band.register));
        } else {
            setFrequency(band.defaultHz);
            setMode(band.defaultMode);
        }
    }

    // ------------------------------------------------------------------
    // Scan

    /**
     * Steps through fromHz..toHz in stepHz from the current frequency and
     * stops on busy channels. voiceOnly skips channels without voice.
     */
    public synchronized void startScan(long fromHz, long toHz, long stepHz, boolean voiceOnly) {
        if (isOff() || stepHz <= 0 || toHz <= fromHz) {
            return;
        }
        DiagLog.i(TAG, "scan " + fromHz + ".." + toHz + " step " + stepHz + (voiceOnly ? ", voice only" : ""));
        scanner = new Scanner(new Scanner.Radio() {
            @Override
            public void tune(long hz) {
                state.frequency = hz;
                set(Keys.FREQUENCY, Commands.setFrequency(hz));
            }

            @Override
            public void readSquelch() {
                queue.read(Keys.meter(Commands.SQUELCH_OPEN), Commands.readMeter(Commands.SQUELCH_OPEN));
            }
        }, fromHz, toHz, stepHz, voiceOnly, state.frequency, System.currentTimeMillis());
        state.scanning = true;
        state.scanHolding = false;
        stateChanged();
    }

    public synchronized void stopScan() {
        if (scanner == null) {
            return;
        }
        DiagLog.i(TAG, "scan stopped on " + scanner.channel());
        scanner = null;
        state.scanning = false;
        state.scanHolding = false;
        state.squelchOpen = RigState.UNKNOWN;
        stateChanged();
    }

    /** From the voice detector: someone talks in the receive audio, or not. */
    public synchronized void setVoice(boolean voice) {
        if (scanner != null) {
            scanner.voice(voice);
        }
    }

    public synchronized void sendCw(String text) {
        String t = text.toUpperCase(Locale.ROOT);
        for (int i = 0; i < t.length(); i += Commands.CW_TEXT_MAX) {
            set(Keys.CW + i, Commands.cwText(t.substring(i, Math.min(t.length(), i + Commands.CW_TEXT_MAX))));
        }
    }

    public synchronized void stopCw() {
        queue.urgent(Keys.CW, Commands.stopCw());
    }

    // ------------------------------------------------------------------
    // Scope

    public synchronized void setScopeOn(boolean on) {
        state.scopeOn = on;
        set(Keys.scope(Commands.SCOPE_ON), Commands.setScope(Commands.SCOPE_ON, on));
        if (on) {
            set(Keys.scope(Commands.SCOPE_OUTPUT), Commands.setScope(Commands.SCOPE_OUTPUT, true));
        }
    }

    /** 0 center, 1 fixed, 2 scroll-C, 3 scroll-F */
    public synchronized void setScopeMode(int mode) {
        state.scopeMode = mode;
        set(Keys.scope(Commands.SCOPE_MODE), Commands.setScopeValue(Commands.SCOPE_MODE, mode));
    }

    /** ± half span in Hz, 2500..500000 */
    public synchronized void setScopeSpan(int halfSpanHz) {
        state.scopeSpan = halfSpanHz;
        set(Keys.scope(Commands.SCOPE_SPAN), Commands.setScopeSpan(halfSpanHz));
    }

    /** 0 fast, 1 mid, 2 slow */
    public synchronized void setScopeSpeed(int speed) {
        state.scopeSpeed = speed;
        set(Keys.scope(Commands.SCOPE_SPEED), Commands.setScopeValue(Commands.SCOPE_SPEED, speed));
    }

    /** Tenths of a dB, -200..200 */
    public synchronized void setScopeRef(int tenths) {
        state.scopeRef = Math.max(-200, Math.min(200, tenths));
        set(Keys.scope(Commands.SCOPE_REF), Commands.setScopeRef(state.scopeRef));
    }

    public synchronized void setScopeHold(boolean hold) {
        state.scopeHold = hold;
        set(Keys.scope(Commands.SCOPE_HOLD), Commands.setScope(Commands.SCOPE_HOLD, hold));
    }

    // ------------------------------------------------------------------
    // Transmit and power

    /**
     * Asks for PTT. Whether the radio really transmits shows in
     * state.transmitting; if it doesn't, EVENT_TX_REFUSED follows.
     */
    public synchronized void setPtt(boolean on) {
        if (isOff()) {
            return;
        }
        if (on && scanner != null) {
            stopScan(); // never transmit on whatever channel the scan is on
        }
        state.pttRequested = on;
        pttAt = System.currentTimeMillis();
        txRefusedReported = false;
        queue.urgent(Keys.PTT, Commands.ptt(on));
        poller.readPttState();
        stateChanged();
    }

    /** 0 off, 1 on, 2 start tuning. Needs an AH-705. */
    public synchronized void setTuner(int value) {
        if (state.tunerAvailable == RigState.NO) {
            listener.onEvent(EVENT_TUNER_MISSING, null);
            return;
        }
        state.tuner = value;
        set(Keys.TUNER, Commands.tuner(value));
    }

    /** Standby: the radio's network side stays up, so it can be switched on again. */
    public synchronized void powerOff() {
        DiagLog.i(TAG, "power off");
        queue.urgent(Keys.POWER, Commands.power(false));
    }

    /** From standby. The radio answers again about 5 s later. */
    public synchronized void powerOn() {
        DiagLog.i(TAG, "power on");
        queue.urgent(Keys.POWER, Commands.power(true));
    }

    /** Diagnostics: sends each command (a body or a whole frame) and reports what came back. */
    public synchronized void probe(List<byte[]> commands, ProbeCallback callback) {
        for (int i = 0; i < commands.size(); i++) {
            queue.probe("probe " + i, commands.get(i), callback);
        }
    }

    // ------------------------------------------------------------------
    // From the radio

    /** Raw bytes from the CI-V stream. */
    public synchronized void onCivData(byte[] data) {
        for (CivFrame f : splitter.feed(data)) {
            handle(f);
        }
        if (changed) {
            stateChanged();
        }
    }

    private void handle(CivFrame f) {
        if (f.isEcho()) {
            heardUs = true;
            unanswered = 0;
            return; // the radio sends back everything we send, on or off
        }
        if (f.to() != CivFrame.CONTROLLER && !f.isBroadcast()) {
            return; // for another controller
        }
        state.framesIn++;
        Command answered = queue.takeAnswered(f);
        if (answered != null) {
            heardUs = true;
            unanswered = 0;
            if (!f.isNg()) {
                refusedReads.remove(answered.key);
            }
        }
        if (f.isNg()) {
            refused(answered);
            return;
        }
        if (answered != null && answered.probe != null) {
            answered.probe.onResult(Hex.of(answered.body), f.toString());
        }
        if (answered != null && answered.isPowerOff() && f.isOk()) {
            setPowered(RigState.NO);
            return;
        }
        if (!f.isOk()) {
            // Data from the radio: it's on. A bare OK says little, the OK to
            // power on comes while the radio is still booting.
            refusedHeartbeats = 0;
            if (state.poweredOn != RigState.YES) {
                setPowered(RigState.YES);
            }
        }

        if (f.command() == Commands.SCOPE && f.sub() == Commands.SCOPE_DATA) {
            scope.feed(f);
        } else if (f.command() == Commands.SETTINGS && f.sub() == Commands.BAND_STACK) {
            bandRecalled(f);
        } else if (f.command() == Commands.SETTINGS && f.sub() == Commands.MEMORY && f.bodyLength() >= 7) {
            if (memoryCallback != null) {
                memoryCallback.onMemory((int) Bcd.decodeBE(f.bytes(), f.offset(2), 2),
                        (int) Bcd.decodeBE(f.bytes(), f.offset(4), 2),
                        MemoryChannel.parse(f.bytes(), f.offset(0), f.bodyLength()));
            }
        } else if (StateDecoder.apply(f, state, recent)) {
            changed = true;
        }
    }

    /** The radio answered NG to the command in flight. */
    private void refused(Command c) {
        state.refusals++;
        if (c == null) {
            return;
        }
        if (c.probe != null) {
            // Probes try anything; their refusals say nothing about power
            c.probe.onResult(Hex.of(c.body), "FA");
            return;
        }
        if (c.key.equals(Keys.TUNER)) {
            // No AH-705 attached
            if (state.tunerAvailable != RigState.NO) {
                DiagLog.i(TAG, "radio refused (FA): " + c + ", no tuner");
            }
            state.tunerAvailable = RigState.NO;
            state.tuner = 0;
            if (c.isSet) {
                listener.onEvent(EVENT_TUNER_MISSING, null);
            }
            changed = true;
            return;
        }
        if (c.isSet || refusedReads.add(c.key)) {
            DiagLog.i(TAG, "radio refused (FA): " + c);
        }
        queue.forgetSet(c.key); // polling brings back the real value
        if (c.key.equals(Keys.FREQUENCY) && !c.isSet
                && ++refusedHeartbeats >= OFF_AFTER_REFUSED_HEARTBEATS) {
            setPowered(RigState.NO);
        } else if (c.isPttOn()) {
            reportTxRefused();
        } else if (c.isSet && state.poweredOn != RigState.NO) {
            listener.onEvent(EVENT_REFUSED, c.key);
        }
    }

    private void timedOut(Command c) {
        unanswered++; // counted by checkListening()
        if (c.probe != null) {
            c.probe.onResult(Hex.of(c.body), "timeout");
        }
    }

    /**
     * Answer to a band recall: the band's last frequency, mode and filter.
     * The radio's register spans more than the amateur band (its 70 cm
     * register held 445 MHz, outside Region 1's 430-440): then go to the
     * band's default instead, as if it had no register.
     */
    private void bandRecalled(CivFrame f) {
        Band band = recalledBand;
        if (band == null || f.bodyLength() < 11) {
            return;
        }
        recalledBand = null;
        long hz = Bcd.decodeLE(f.bytes(), f.offset(4), 5);
        if (hz < band.startHz || hz > band.endHz) {
            DiagLog.i(TAG, "band " + band.name + ": the radio's last " + hz + " Hz is outside the band, going to "
                    + band.defaultHz);
            setFrequency(band.defaultHz);
            setMode(band.defaultMode);
            return;
        }
        int filter = f.at(10);
        if (filter >= 1 && filter <= 3) {
            state.filter = filter;
        }
        setFrequency(hz);
        setMode(f.at(9));
    }

    private void setPowered(int value) {
        int before = state.poweredOn;
        if (before == value) {
            return;
        }
        state.poweredOn = value;
        refusedHeartbeats = 0;
        if (value == RigState.NO) {
            DiagLog.i(TAG, "radio is off (standby)");
            state.transmitting = false;
            state.pttOn = false;
            state.pttRequested = false;
            state.sMeter = 0;
            queue.clear();
            listener.onEvent(EVENT_POWERED_OFF, null);
        } else {
            DiagLog.i(TAG, "radio is on");
            // Fresh start after power on, or the first answers after connecting
            poller.readAll();
            set(Keys.scope(Commands.SCOPE_ON), Commands.setScope(Commands.SCOPE_ON, true));
            set(Keys.scope(Commands.SCOPE_OUTPUT), Commands.setScope(Commands.SCOPE_OUTPUT, true));
            if (before == RigState.NO) {
                listener.onEvent(EVENT_POWERED_ON, null);
            }
        }
        changed = true;
    }

    // ------------------------------------------------------------------
    // Queue and timers

    private synchronized void sendNext() {
        long now = System.currentTimeMillis();
        Command late = queue.takeTimedOut(now);
        if (late != null) {
            timedOut(late);
        }
        Command c = queue.next(now);
        if (c != null) {
            state.framesOut++;
            sender.sendCiv(c.frameFor(state.civAddress));
        }
    }

    /** Scanning and between channels: polling waits, the scan needs the queue. */
    private boolean scanStepping() {
        return scanner != null && !scanner.holding();
    }

    private void scanTick() {
        if (scanner == null) {
            return;
        }
        if (isOff()) {
            stopScan();
            return;
        }
        String event = scanner.tick(System.currentTimeMillis(), state);
        if (event != null) {
            DiagLog.i(TAG, "scan: " + event);
        }
        if (state.scanHolding != scanner.holding() || event != null) {
            state.scanHolding = scanner.holding();
            changed = true;
        }
    }

    private void checkListening() {
        if (notListeningReported) {
            return;
        }
        boolean deafAtStart = !heardUs && System.currentTimeMillis() - startedAt > NOT_LISTENING_MS;
        boolean wentDeaf = unanswered >= NOT_LISTENING_COMMANDS;
        if (deafAtStart || wentDeaf) {
            notListeningReported = true;
            DiagLog.i(TAG, deafAtStart ? "no echo or answer since connecting, the radio doesn't listen"
                    : unanswered + " commands without echo or answer, the radio doesn't listen");
            listener.onEvent(EVENT_NOT_LISTENING, null);
        }
    }

    private void checkTxConfirmed() {
        if (state.pttRequested && !state.transmitting && System.currentTimeMillis() - pttAt > TX_CONFIRM_MS) {
            reportTxRefused();
        }
    }

    private void reportTxRefused() {
        if (!txRefusedReported) {
            txRefusedReported = true;
            DiagLog.i(TAG, "radio does not transmit");
            listener.onEvent(EVENT_TX_REFUSED, null);
        }
    }

    private void set(String key, byte[] body) {
        queue.set(key, body, System.currentTimeMillis());
        stateChanged();
    }

    private boolean isOff() {
        return state.poweredOn == RigState.NO;
    }

    private final StateDecoder.Recent recent = new StateDecoder.Recent() {
        @Override
        public boolean recentlySet(String key) {
            return queue.recentlySet(key, System.currentTimeMillis());
        }
    };

    /** Publishes a copy of the state for the UI and tells it. */
    private void stateChanged() {
        changed = false;
        published = state.copy();
        listener.onStateChanged();
    }

    /** Fixed delay, not rate: after the phone held the app asleep, missed runs don't all come at once. */
    private void every(int periodMs, int firstMs, final Runnable task) {
        timer.scheduleWithFixedDelay(new Runnable() {
            @Override
            public void run() {
                synchronized (Rig.this) {
                    try {
                        task.run();
                        if (changed) {
                            stateChanged();
                        }
                    } catch (RuntimeException e) {
                        DiagLog.i(TAG, "task failed: " + e);
                    }
                }
            }
        }, firstMs, periodMs, TimeUnit.MILLISECONDS);
    }
}

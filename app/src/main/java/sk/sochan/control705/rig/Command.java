package sk.sochan.control705.rig;

import sk.sochan.control705.civ.CivFrame;
import sk.sochan.control705.civ.Hex;
import sk.sochan.control705.radio.Commands;

/** One CI-V request waiting in the queue or for its answer. */
final class Command {

    final String key;
    /** Command body, or a whole frame typed in the diagnostics screen. */
    final byte[] body;
    final boolean isSet;
    /** Set for diagnostics probes: they report their answer instead of changing the state. */
    final Rig.ProbeCallback probe;

    Command(String key, byte[] body, boolean isSet, Rig.ProbeCallback probe) {
        this.key = key;
        this.body = body;
        this.isSet = isSet;
        this.probe = probe;
    }

    boolean isWholeFrame() {
        return body.length > 5 && (body[0] & 0xff) == CivFrame.PREAMBLE;
    }

    byte[] frameFor(int address) {
        return isWholeFrame() ? body : CivFrame.build(address, body);
    }

    int command() {
        return body[start()] & 0xff;
    }

    /** -1 without a sub command. */
    int sub() {
        int i = start() + 1;
        return i < body.length && (body[i] & 0xff) != CivFrame.END ? body[i] & 0xff : -1;
    }

    /** Whether the frame is this command's answer (OK and NG are handled by the caller). */
    boolean isAnsweredBy(CivFrame f) {
        if (f.command() != command()) {
            return false;
        }
        if (f.command() == Commands.SCOPE && f.sub() == Commands.SCOPE_DATA) {
            return sub() == Commands.SCOPE_DATA; // scope data isn't the answer to a scope setting
        }
        return !hasSubCommand(f.command()) || sub() < 0 || f.sub() == sub();
    }

    boolean isPowerOff() {
        return command() == Commands.POWER && sub() == 0x00;
    }

    boolean isPttOn() {
        return key.equals(Keys.PTT) && body.length > 2 && body[2] != 0;
    }

    @Override
    public String toString() {
        return key + " [" + Hex.of(body) + "]";
    }

    private int start() {
        return isWholeFrame() ? 4 : 0;
    }

    private static boolean hasSubCommand(int command) {
        switch (command) {
            case Commands.LEVEL:
            case Commands.METER:
            case Commands.FUNCTION:
            case Commands.TRANSCEIVER_ID:
            case Commands.SETTINGS:
            case Commands.TX:
            case Commands.RIT:
            case Commands.VFO_FREQUENCY:
            case Commands.VFO_MODE:
            case Commands.SCOPE:
                return true;
            default:
                return false;
        }
    }
}

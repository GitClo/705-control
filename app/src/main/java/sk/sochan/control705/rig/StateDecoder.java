package sk.sochan.control705.rig;

import sk.sochan.control705.civ.Bcd;
import sk.sochan.control705.civ.CivFrame;
import sk.sochan.control705.radio.Commands;
import sk.sochan.control705.radio.FilterWidth;
import sk.sochan.control705.radio.GpsPosition;
import sk.sochan.control705.radio.Function;
import sk.sochan.control705.radio.Level;

/**
 * Applies what the radio reports (answers and transceive broadcasts) to the
 * state. Values the user changed a moment ago are left alone, so a slider
 * doesn't jump back while the radio catches up.
 */
final class StateDecoder {

    interface Recent {
        /** The user changed this setting a moment ago. */
        boolean recentlySet(String key);
    }

    private StateDecoder() {
    }

    /** Returns true if the frame was understood (the state may have changed). */
    static boolean apply(CivFrame f, RigState s, Recent recent) {
        int n = f.bodyLength();
        switch (f.command()) {
            case Commands.FREQUENCY_BROADCAST:
            case Commands.READ_FREQUENCY:
                if (n >= 6 && !recent.recentlySet(Keys.FREQUENCY)) {
                    s.frequency = Bcd.decodeLE(f.bytes(), f.offset(1), 5);
                }
                return true;
            case Commands.MODE_BROADCAST:
            case Commands.READ_MODE:
                if (n >= 2 && !recent.recentlySet(Keys.MODE)) {
                    s.mode = f.at(1);
                    if (n >= 3) {
                        s.filter = f.at(2);
                    }
                }
                return true;
            case Commands.VFO_FREQUENCY:
                if (n >= 7) {
                    long hz = Bcd.decodeLE(f.bytes(), f.offset(2), 5);
                    if (f.sub() == 0x00 && !recent.recentlySet(Keys.FREQUENCY)) {
                        s.frequency = hz;
                    } else if (f.sub() == 0x01) {
                        s.otherFrequency = hz;
                    }
                }
                return true;
            case Commands.SPLIT:
                if (n >= 2 && !recent.recentlySet(Keys.SPLIT)) {
                    s.split = f.sub() == 0x01;
                    s.duplex = f.sub() == 0x11 ? 1 : f.sub() == 0x12 ? 2 : 0;
                }
                return true;
            case Commands.READ_DUPLEX_OFFSET:
                if (n >= 4 && !recent.recentlySet(Keys.DUPLEX_OFFSET)) {
                    s.duplexOffset = Bcd.decodeLE(f.bytes(), f.offset(1), 3) * 100;
                }
                return true;
            case Commands.TONE:
                if (n >= 5 && !recent.recentlySet(Keys.tone(f.sub()))) {
                    int tenths = (int) Bcd.decodeBE(f.bytes(), f.offset(2), 3);
                    if (f.sub() == Commands.REPEATER_TONE) {
                        s.repeaterTone = tenths;
                    } else if (f.sub() == Commands.TSQL_TONE) {
                        s.tsqlTone = tenths;
                    }
                }
                return true;
            case Commands.ATTENUATOR:
                if (n >= 2 && !recent.recentlySet(Keys.ATTENUATOR)) {
                    s.attenuator = Bcd.decodeByte(f.sub());
                }
                return true;
            case Commands.LEVEL:
                return level(f, s, recent);
            case Commands.FUNCTION:
                return function(f, s, recent);
            case Commands.METER:
                return meter(f, s);
            case Commands.SETTINGS:
                return settings(f, s, recent);
            case Commands.TX:
                return tx(f, s, recent);
            case Commands.SCOPE:
                return scope(f, s, recent);
            case Commands.GPS:
                if (f.sub() == Commands.GPS_POSITION) {
                    // GPS switched off: the radio answers 23 00 FF; parse() gives null for that too
                    s.position = GpsPosition.parse(f.bytes(), f.offset(2), n - 2);
                }
                return true;
            default:
                return false;
        }
    }

    private static boolean level(CivFrame f, RigState s, Recent recent) {
        Level l = Level.forSub(f.sub());
        if (l == null || f.bodyLength() < 4) {
            return false;
        }
        if (!recent.recentlySet(Keys.level(l))) {
            s.setLevel(l, Bcd.decodeLevel(f.bytes(), f.offset(2)));
        }
        return true;
    }

    private static boolean function(CivFrame f, RigState s, Recent recent) {
        Function fn = Function.forSub(f.sub());
        if (fn == null || f.bodyLength() < 3) {
            return false;
        }
        if (!recent.recentlySet(Keys.function(fn))) {
            s.setFunction(fn, f.at(2));
        }
        return true;
    }

    private static boolean meter(CivFrame f, RigState s) {
        if (f.sub() == Commands.OVERFLOW && f.bodyLength() >= 3) {
            s.overflow = f.at(2) != 0;
            return true;
        }
        if (f.sub() == Commands.SQUELCH_OPEN && f.bodyLength() >= 3) {
            s.squelchOpen = f.at(2) != 0 ? RigState.YES : RigState.NO;
            return true;
        }
        if (f.bodyLength() < 4) {
            return false;
        }
        int v = Bcd.decodeLevel(f.bytes(), f.offset(2));
        switch (f.sub()) {
            case Commands.S_METER: s.sMeter = v; break;
            case Commands.PO: s.po = v; break;
            case Commands.SWR: s.swr = v; break;
            case Commands.ALC: s.alc = v; break;
            case Commands.COMP: s.comp = v; break;
            case Commands.VD: s.vd = v; break;
            case Commands.ID: s.id = v; break;
            default: return false;
        }
        updateTransmitting(s);
        return true;
    }

    private static boolean settings(CivFrame f, RigState s, Recent recent) {
        if (f.sub() == Commands.DATA_MODE && f.bodyLength() >= 3) {
            if (!recent.recentlySet(Keys.DATA_MODE)) {
                s.dataMode = f.at(2) != 0;
            }
            return true;
        }
        if (f.sub() == Commands.FILTER_WIDTH && f.bodyLength() >= 3) {
            if (!recent.recentlySet(Keys.FILTER_WIDTH)) {
                s.filterWidth = FilterWidth.hz(s.mode, Bcd.decodeByte(f.at(2)));
            }
            return true;
        }
        return false;
    }

    private static boolean tx(CivFrame f, RigState s, Recent recent) {
        if (f.bodyLength() < 3) {
            return false;
        }
        if (f.sub() == Commands.PTT) {
            s.pttOn = f.at(2) != 0;
            if (!s.pttOn) {
                s.po = 0;
                s.id = 0;
            }
            updateTransmitting(s);
            return true;
        }
        if (f.sub() == Commands.TUNER) {
            s.tunerAvailable = RigState.YES;
            if (!recent.recentlySet(Keys.TUNER)) {
                s.tuner = f.at(2);
            }
            return true;
        }
        return false;
    }

    private static boolean scope(CivFrame f, RigState s, Recent recent) {
        int n = f.bodyLength();
        int setting = f.sub();
        if (recent.recentlySet(Keys.scope(setting))) {
            return true;
        }
        switch (setting) {
            case Commands.SCOPE_ON:
                if (n >= 3) {
                    s.scopeOn = f.at(2) != 0;
                }
                return true;
            case Commands.SCOPE_MODE:
                if (n >= 4) {
                    s.scopeMode = f.at(3);
                }
                return true;
            case Commands.SCOPE_SPAN:
                if (n >= 6) {
                    s.scopeSpan = (int) Bcd.decodeLE(f.bytes(), f.offset(3), Math.min(5, n - 3));
                }
                return true;
            case Commands.SCOPE_HOLD:
                if (n >= 4) {
                    s.scopeHold = f.at(3) != 0;
                }
                return true;
            case Commands.SCOPE_REF:
                if (n >= 6) {
                    int tenths = Bcd.decodeByte(f.at(3)) * 10 + (f.at(4) >> 4);
                    s.scopeRef = f.at(5) != 0 ? -tenths : tenths;
                }
                return true;
            case Commands.SCOPE_SPEED:
                if (n >= 4) {
                    s.scopeSpeed = f.at(3);
                }
                return true;
            default:
                return false;
        }
    }

    /**
     * Where the radio refuses to transmit it still reports PTT on, but Po and
     * the drain current stay 0. Measured: real TX at 0.4 W gave Po 16, Id 38.
     */
    private static void updateTransmitting(RigState s) {
        s.transmitting = s.pttOn && (s.po > 0 || s.id > 0);
    }
}

package sk.sochan.control705.rig;

import sk.sochan.control705.radio.Function;
import sk.sochan.control705.radio.Level;

/**
 * Names of the settings in the command queue. A read and a set of the same
 * setting share a key, so a pending set replaces the read, and repeated
 * sets (slider drags) collapse into one.
 */
final class Keys {

    static final String FREQUENCY = "frequency";
    static final String OTHER_FREQUENCY = "other frequency";
    static final String MODE = "mode";
    static final String DATA_MODE = "data mode";
    static final String FILTER_WIDTH = "filter width";
    static final String SPLIT = "split";
    static final String ATTENUATOR = "attenuator";
    static final String VFO = "vfo";
    static final String VFO_EQUAL = "vfo equal";
    static final String PTT = "ptt";
    static final String PTT_STATE = "ptt state";
    static final String TUNER = "tuner";
    static final String POWER = "power";
    static final String BAND = "band";
    static final String CW = "cw";
    static final String GPS = "gps";
    static final String DUPLEX_OFFSET = "duplex offset";

    static final String MEMORY_GROUP = "memory group";
    static final String MEMORY_CHANNEL = "memory channel";

    static String memory(int group, int channel) {
        return "memory " + group + " " + channel;
    }

    static String memoryWrite(int group, int channel) {
        return "memory write " + group + " " + channel;
    }

    static String tone(int sub) {
        return "tone " + sub;
    }

    private Keys() {
    }

    static String level(Level l) {
        return "level " + l;
    }

    static String function(Function f) {
        return "function " + f;
    }

    static String meter(int sub) {
        return "meter " + sub;
    }

    static String scope(int setting) {
        return "scope " + setting;
    }
}

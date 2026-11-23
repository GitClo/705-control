package sk.sochan.control705.lan;

/** Where the radio is and how to log in. */
public final class ConnectionSettings {

    /** Name the radio shows as the connected computer (max 16 characters). */
    public static final String CLIENT_NAME = "705 Control";
    /** Address of the IC-705 in access point mode. */
    public static final String RADIO_AP_ADDRESS = "192.168.59.1";

    public String host = RADIO_AP_ADDRESS;
    public int controlPort = 50001;
    public String username = "";
    public String password = "";
    /** RX and TX audio sample rate, Hz. */
    public int sampleRate = 48000;
    /** TX audio buffer on the radio side, ms. */
    public int txLatencyMs = 150;
}

package sk.sochan.control705.app;

import android.content.Context;
import android.content.SharedPreferences;

import sk.sochan.control705.lan.ConnectionSettings;
import sk.sochan.control705.radio.Region;

/** Everything the user can set, kept in SharedPreferences. */
public final class AppSettings {

    // Keys; the radio fields are stored as text, as typed
    private static final String RADIO_HOST = "radioHost";
    private static final String RADIO_PORT = "radioPort";
    private static final String RADIO_USER = "radioUser";
    private static final String RADIO_PASSWORD = "radioPassword";
    private static final String SAMPLE_RATE = "sampleRate";
    private static final String TX_LATENCY = "txLatency";
    private static final String KEEP_SCREEN_ON = "keepScreenOn";
    private static final String PTT_TOGGLE = "pttToggle";
    private static final String TUNING_STEP = "tuningStep";
    private static final String REGION = "iaruRegion";
    private static final String FREQUENCY_IN_KHZ = "frequencyInKhz";
    private static final String ONBOARDED = "onboarded";
    private static final String WAVELOG_ENABLED = "wavelogEnabled";
    private static final String WAVELOG_URL = "wavelogUrl";
    private static final String WAVELOG_KEY = "wavelogKey";
    private static final String WAVELOG_RADIO = "wavelogRadio";
    private static final String WAVELOG_STATION_ID = "wavelogStationId";
    private static final String WAVELOG_STATION_NAME = "wavelogStationName";
    private static final String WAVELOG_STATION_GRID = "wavelogStationGrid";

    public static final String DEFAULT_PORT = "50001";
    /** How the radio shows up in Wavelog's Live QSO. */
    public static final String DEFAULT_WAVELOG_RADIO = "IC-705";
    public static final String DEFAULT_SAMPLE_RATE = "48000";
    public static final String DEFAULT_TX_LATENCY = "150";

    private final SharedPreferences prefs;

    public AppSettings(Context context) {
        prefs = context.getSharedPreferences("radio", Context.MODE_PRIVATE);
    }

    public String radioHost() {
        return prefs.getString(RADIO_HOST, ConnectionSettings.RADIO_AP_ADDRESS);
    }

    public String radioPort() {
        return prefs.getString(RADIO_PORT, DEFAULT_PORT);
    }

    public String radioUser() {
        return prefs.getString(RADIO_USER, "");
    }

    public String radioPassword() {
        return prefs.getString(RADIO_PASSWORD, "");
    }

    public String sampleRate() {
        return prefs.getString(SAMPLE_RATE, DEFAULT_SAMPLE_RATE);
    }

    public String txLatency() {
        return prefs.getString(TX_LATENCY, DEFAULT_TX_LATENCY);
    }

    public boolean keepScreenOn() {
        return prefs.getBoolean(KEEP_SCREEN_ON, false);
    }

    public boolean pttToggle() {
        return prefs.getBoolean(PTT_TOGGLE, false);
    }

    public int tuningStep() {
        return prefs.getInt(TUNING_STEP, 100);
    }

    public void setTuningStep(int hz) {
        prefs.edit().putInt(TUNING_STEP, hz).apply();
    }

    /** The unit last used on the frequency keypad. */
    public boolean frequencyInKhz() {
        return prefs.getBoolean(FREQUENCY_IN_KHZ, false);
    }

    public void setFrequencyInKhz(boolean khz) {
        prefs.edit().putBoolean(FREQUENCY_IN_KHZ, khz).apply();
    }

    public Region region() {
        return Region.of(prefs.getInt(REGION, 1));
    }

    public void setRegion(Region region) {
        prefs.edit().putInt(REGION, region.number()).apply();
    }

    public boolean wavelogEnabled() {
        return prefs.getBoolean(WAVELOG_ENABLED, false);
    }

    public String wavelogUrl() {
        return prefs.getString(WAVELOG_URL, "");
    }

    public String wavelogKey() {
        return prefs.getString(WAVELOG_KEY, "");
    }

    public String wavelogRadioName() {
        String name = prefs.getString(WAVELOG_RADIO, "").trim();
        return name.isEmpty() ? DEFAULT_WAVELOG_RADIO : name;
    }

    /** Station location QSOs are logged into, 0 if none chosen yet. */
    public int wavelogStationId() {
        return prefs.getInt(WAVELOG_STATION_ID, 0);
    }

    public String wavelogStationName() {
        return prefs.getString(WAVELOG_STATION_NAME, "");
    }

    /** The locator of the chosen station location, empty if unknown. */
    public String wavelogStationGrid() {
        return prefs.getString(WAVELOG_STATION_GRID, "");
    }

    /** Everything QSO logging needs is set. */
    public boolean canLogQso() {
        return !wavelogUrl().isEmpty() && !wavelogKey().isEmpty() && wavelogStationId() > 0;
    }

    public void saveWavelog(boolean enabled, String url, String key, String radioName, int stationId,
                            String stationName, String stationGrid) {
        prefs.edit()
                .putBoolean(WAVELOG_ENABLED, enabled)
                .putString(WAVELOG_URL, url.trim())
                .putString(WAVELOG_KEY, key.trim())
                .putString(WAVELOG_RADIO, radioName.trim())
                .putInt(WAVELOG_STATION_ID, stationId)
                .putString(WAVELOG_STATION_NAME, stationName)
                .putString(WAVELOG_STATION_GRID, stationGrid)
                .apply();
    }

    public boolean onboarded() {
        return prefs.getBoolean(ONBOARDED, false);
    }

    public void setOnboarded() {
        prefs.edit().putBoolean(ONBOARDED, true).apply();
    }

    public boolean isConfigured() {
        return !radioUser().isEmpty();
    }

    public void saveRadio(String host, String user, String password) {
        prefs.edit()
                .putString(RADIO_HOST, host.trim())
                .putString(RADIO_USER, user.trim())
                .putString(RADIO_PASSWORD, password)
                .apply();
    }

    public void saveAll(String host, String port, String user, String password, String sampleRate,
                        String txLatency, boolean keepScreenOn, boolean pttToggle) {
        prefs.edit()
                .putString(RADIO_HOST, host.trim())
                .putString(RADIO_PORT, port.trim())
                .putString(RADIO_USER, user.trim())
                .putString(RADIO_PASSWORD, password)
                .putString(SAMPLE_RATE, sampleRate)
                .putString(TX_LATENCY, txLatency.trim())
                .putBoolean(KEEP_SCREEN_ON, keepScreenOn)
                .putBoolean(PTT_TOGGLE, pttToggle)
                .apply();
    }

    public ConnectionSettings connection() {
        ConnectionSettings c = new ConnectionSettings();
        c.host = radioHost().trim();
        c.controlPort = number(radioPort(), 50001);
        c.username = radioUser();
        c.password = radioPassword();
        c.sampleRate = number(sampleRate(), 48000);
        c.txLatencyMs = number(txLatency(), 150);
        return c;
    }

    private static int number(String s, int fallback) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}

package sk.sochan.control705.logbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Wavelog's HTTP API (docs.wavelog.org/developer/api). The key goes in the
 * JSON body (in the path for station_info); radio and qso need a key with
 * write rights. Blocking calls: use them off the main thread. Plain Java.
 */
public final class WavelogClient {

    private static final int TIMEOUT_MS = 8000;

    /** A station location ("station profile") of the key's owner. */
    public static final class Station {
        public final int id;
        public final String name;
        public final String callsign;
        /** Maidenhead locator of the location; Wavelog refuses QSOs logged with another MY_GRIDSQUARE. */
        public final String gridsquare;

        public Station(int id, String name, String callsign, String gridsquare) {
            this.id = id;
            this.name = name;
            this.callsign = callsign != null ? callsign : "";
            this.gridsquare = gridsquare != null ? gridsquare : "";
        }

        /** "Home (OM0ABC)", how the settings list it. */
        @Override
        public String toString() {
            return callsign.isEmpty() ? name : name + " (" + callsign + ")";
        }
    }

    private final String apiUrl;
    private final String key;

    /** baseUrl as the user types it: "https://log.example.com", with or without "/index.php". */
    public WavelogClient(String baseUrl, String key) {
        this.apiUrl = apiUrl(baseUrl);
        this.key = key.trim();
    }

    static String apiUrl(String baseUrl) {
        String url = baseUrl.trim();
        if (!url.contains("://")) {
            url = "https://" + url;
        }
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        if (url.endsWith("/index.php")) {
            url = url.substring(0, url.length() - "/index.php".length());
        }
        return url + "/index.php/api/";
    }

    /** Checks the address and the key; returns Wavelog's version. */
    public String version() throws IOException {
        Map<String, Object> answer = Json.parseObject(request("version", Json.object("key", key)));
        String version = Json.string(answer, "version");
        if (version == null) {
            throw new IOException("not a Wavelog answer");
        }
        return version;
    }

    /** The key owner's station locations, to log QSOs into one of them. */
    public List<Station> stations() throws IOException {
        List<Station> stations = new ArrayList<>();
        for (Object o : Json.parseArray(request("station_info/" + URLEncoder.encode(key, "UTF-8"), null))) {
            if (o instanceof Map) {
                Map<?, ?> m = (Map<?, ?>) o;
                String id = Json.string(m, "station_id");
                if (id != null) {
                    stations.add(new Station(Integer.parseInt(id), Json.string(m, "station_profile_name"),
                            Json.string(m, "station_callsign"), Json.string(m, "station_gridsquare")));
                }
            }
        }
        return stations;
    }

    /**
     * What the radio is tuned to, for Live QSO. Power in whole watts
     * (Wavelog 3.2 refuses decimals), negative to leave it out.
     */
    public void sendRadio(String radio, long hz, String mode, int watts) throws IOException {
        String body = watts >= 0
                ? Json.object("key", key, "radio", radio, "frequency", hz, "mode", mode, "power", watts)
                : Json.object("key", key, "radio", radio, "frequency", hz, "mode", mode);
        request("radio", body);
    }

    /**
     * Logs one QSO. Wavelog checks for duplicates itself and refuses them
     * (an IOException saying "Duplicate for ...").
     */
    public void logQso(int stationId, Qso qso) throws IOException {
        request("qso", Json.object("key", key, "station_profile_id", stationId, "type", "adif",
                "string", qso.adif()));
    }

    /** POSTs the JSON body (GET if null); a non-2xx answer becomes an IOException with Wavelog's reason. */
    private String request(String endpoint, String body) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(apiUrl + endpoint).openConnection();
        try {
            c.setConnectTimeout(TIMEOUT_MS);
            c.setReadTimeout(TIMEOUT_MS);
            c.setRequestProperty("Accept", "application/json");
            if (body != null) {
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                c.setDoOutput(true);
                c.setRequestMethod("POST");
                // Not streamed: in streaming mode a 401 loses its body, and with it Wavelog's reason
                c.setRequestProperty("Content-Type", "application/json");
                try (OutputStream out = c.getOutputStream()) {
                    out.write(bytes);
                }
            }
            int code = c.getResponseCode();
            String answer = read(code < 400 ? c.getInputStream() : c.getErrorStream());
            if (code / 100 != 2) {
                throw new IOException("HTTP " + code + ": " + reason(Json.parseObject(answer), code));
            }
            return answer;
        } finally {
            c.disconnect();
        }
    }

    /**
     * Why Wavelog refused: its "reason", or for a refused QSO import the
     * last message ("Date/Time: ... Duplicate for ...<br>").
     */
    private static String reason(Map<String, Object> answer, int code) {
        String reason = Json.string(answer, "reason");
        if (reason != null) {
            return reason;
        }
        Object messages = answer.get("messages");
        if (messages instanceof List) {
            for (int i = ((List<?>) messages).size() - 1; i >= 0; i--) {
                String m = String.valueOf(((List<?>) messages).get(i)).replaceAll("<[^>]*>", "").trim();
                if (!m.isEmpty()) {
                    return m;
                }
            }
        }
        // No reason in the answer (not Wavelog, or a proxy in between)
        switch (code) {
            case 401: return "missing or invalid api key";
            case 403: return "the key has no write rights";
            case 404: return "no Wavelog API at this address";
            default: return "unexpected answer";
        }
    }

    private static String read(InputStream in) throws IOException {
        if (in == null) {
            return "";
        }
        try (InputStream s = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            for (int n; (n = s.read(buf)) > 0; ) {
                out.write(buf, 0, n);
            }
            return out.toString("UTF-8");
        }
    }
}

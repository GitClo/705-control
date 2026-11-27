package sk.sochan.control705.logbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Wavelog's HTTP API (docs.wavelog.org/developer/api). The key goes in the
 * JSON body; /api/radio needs a key with write rights. Blocking calls: use
 * them off the main thread. Plain Java.
 */
public final class WavelogClient {

    private static final int TIMEOUT_MS = 8000;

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
        String answer = post("version", Json.object("key", key));
        String version = Json.field(answer, "version");
        if (version == null) {
            throw new IOException("Not a Wavelog answer: " + shorten(answer));
        }
        return version;
    }

    /**
     * What the radio is tuned to, for Live QSO. Power in whole watts
     * (Wavelog 3.2 refuses decimals), negative to leave it out.
     */
    public void sendRadio(String radio, long hz, String mode, int watts) throws IOException {
        String body = watts >= 0
                ? Json.object("key", key, "radio", radio, "frequency", hz, "mode", mode, "power", watts)
                : Json.object("key", key, "radio", radio, "frequency", hz, "mode", mode);
        post("radio", body);
    }

    /** POSTs JSON; a non-2xx answer becomes an IOException with Wavelog's reason. */
    private String post(String endpoint, String body) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(apiUrl + endpoint).openConnection();
        try {
            c.setConnectTimeout(TIMEOUT_MS);
            c.setReadTimeout(TIMEOUT_MS);
            c.setDoOutput(true);
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Accept", "application/json");
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            c.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream out = c.getOutputStream()) {
                out.write(bytes);
            }
            int code = c.getResponseCode();
            String answer = read(code < 400 ? c.getInputStream() : c.getErrorStream());
            if (code / 100 != 2) {
                String reason = Json.field(answer, "reason");
                throw new IOException("HTTP " + code + ": " + (reason != null ? reason : meaning(code)));
            }
            return answer;
        } finally {
            c.disconnect();
        }
    }

    /** For answers without Wavelog's reason (some HTTP stacks drop the body of a 401). */
    private static String meaning(int code) {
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

    private static String shorten(String s) {
        return s.length() > 80 ? s.substring(0, 80) + "…" : s;
    }
}

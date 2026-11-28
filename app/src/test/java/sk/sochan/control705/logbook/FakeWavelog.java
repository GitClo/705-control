package sk.sochan.control705.logbook;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * A tiny HTTP server answering like Wavelog's Api.php (unit tests run
 * against android.jar, which has no com.sun.net.httpserver). One request
 * per connection, as HttpURLConnection sends them here.
 */
final class FakeWavelog {

    static final String KEY = "wl-good-key";
    static final String READ_ONLY_KEY = "wl-read-key";

    private final ServerSocket socket;
    private final Set<String> logged = new HashSet<>();
    volatile String lastRadioBody;
    volatile String lastQsoBody;

    FakeWavelog() throws IOException {
        socket = new ServerSocket(0, 10, InetAddress.getLoopbackAddress());
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                serve();
            }
        }, "fake-wavelog");
        t.setDaemon(true);
        t.start();
    }

    String url() {
        return "http://127.0.0.1:" + socket.getLocalPort();
    }

    void close() throws IOException {
        socket.close();
    }

    private void serve() {
        while (!socket.isClosed()) {
            try (Socket s = socket.accept()) {
                BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                String path = in.readLine().split(" ")[1];
                int length = 0;
                for (String line; !(line = in.readLine()).isEmpty(); ) {
                    if (line.toLowerCase().startsWith("content-length:")) {
                        length = Integer.parseInt(line.substring(15).trim());
                    }
                }
                char[] body = new char[length];
                for (int n = 0; n < length; ) {
                    n += in.read(body, n, length - n);
                }
                String[] answer = answer(path, new String(body));
                byte[] bytes = answer[1].getBytes(StandardCharsets.UTF_8);
                OutputStream out = s.getOutputStream();
                out.write(("HTTP/1.1 " + answer[0] + "\r\nContent-Type: application/json\r\nContent-Length: "
                        + bytes.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
                out.write(bytes);
                out.flush();
            } catch (IOException e) {
                return;
            }
        }
    }

    /** Status line and body, as the real API answered (Wavelog 3.2.5, measured with curl). */
    private String[] answer(String path, String body) {
        if (path.startsWith("/index.php/api/station_info/")) {
            return path.endsWith("/" + KEY)
                    ? new String[]{"200 OK", "[{\"station_id\":\"1\",\"station_profile_name\":\"Home\","
                    + "\"station_callsign\":\"OM0TEST\",\"station_active\":\"1\"}]"}
                    : new String[]{"401 Unauthorized", "{\"status\":\"failed\",\"reason\":\"missing or invalid api key\"}"};
        }
        Map<String, Object> request = Json.parseObject(body);
        String key = Json.string(request, "key");
        boolean known = KEY.equals(key) || READ_ONLY_KEY.equals(key);
        if (path.equals("/index.php/api/version")) {
            return known ? new String[]{"200 OK", "{\"status\":\"ok\",\"version\":\"2.1\"}"}
                    : new String[]{"401 Unauthorized", "{\"status\":\"failed\",\"reason\":\"missing or invalid api key\"}"};
        }
        if (path.equals("/index.php/api/radio")) {
            if (READ_ONLY_KEY.equals(key)) {
                return new String[]{"403 Forbidden",
                        "{\"status\":\"failed\",\"reason\":\"API key does not have write permissions\"}"};
            }
            lastRadioBody = body;
            return new String[]{"200 OK", "{\"status\":\"success\"}"};
        }
        if (path.equals("/index.php/api/qso")) {
            if (!"1".equals(Json.string(request, "station_profile_id"))) {
                return new String[]{"401 Unauthorized",
                        "{\"status\":\"failed\",\"reason\":\"station id does not belong to the API key owner.\"}"};
            }
            lastQsoBody = body;
            String adif = Json.string(request, "string");
            String call = adif.substring(adif.indexOf('>') + 1, adif.indexOf(' '));
            if (!logged.add(call)) {
                return new String[]{"400 Bad Request", "{\"status\":\"abort\",\"type\":\"adif\",\"string\":\"\","
                        + "\"adif_count\":1,\"adif_errors\":1,\"messages\":[\"\",\"Date\\/Time: 2026-11-29 14:30:00 "
                        + "Callsign: " + call + " Band: 70cm Duplicate for OM0TEST<br>\"]}"};
            }
            return new String[]{"201 Created", "{\"status\":\"created\",\"type\":\"adif\",\"string\":\"\","
                    + "\"adif_count\":1,\"adif_errors\":0,\"messages\":[\"\"]}"};
        }
        return new String[]{"404 Not Found", "{}"};
    }
}

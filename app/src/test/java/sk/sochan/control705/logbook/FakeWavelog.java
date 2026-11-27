package sk.sochan.control705.logbook;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * A tiny HTTP server answering like Wavelog's Api.php (unit tests run
 * against android.jar, which has no com.sun.net.httpserver). One request
 * per connection, as HttpURLConnection sends them here.
 */
final class FakeWavelog {

    static final String KEY = "wl-good-key";
    static final String READ_ONLY_KEY = "wl-read-key";

    private final ServerSocket socket;
    volatile String lastRadioBody;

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

    /** Status line and body, as the real API answers. */
    private String[] answer(String path, String body) {
        String key = Json.field(body, "key");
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
        return new String[]{"404 Not Found", "{}"};
    }
}

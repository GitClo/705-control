package sk.sochan.control705.logbook;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.fail;

import java.io.IOException;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Against FakeWavelog, which answers like Wavelog's Api.php. */
public class WavelogClientTest {

    private FakeWavelog server;

    @Before
    public void start() throws IOException {
        server = new FakeWavelog();
    }

    @After
    public void stop() throws IOException {
        server.close();
    }

    @Test
    public void versionChecksTheKey() throws IOException {
        assertEquals("2.1", new WavelogClient(server.url(), FakeWavelog.KEY).version());
        try {
            new WavelogClient(server.url(), "wrong").version();
            fail();
        } catch (IOException e) {
            assertEquals("HTTP 401: missing or invalid api key", e.getMessage());
        }
    }

    @Test
    public void sendsTheRadio() throws IOException {
        new WavelogClient(server.url() + "/index.php/", FakeWavelog.KEY).sendRadio("IC-705", 433500000, "FM", 5);
        String body = server.lastRadioBody;
        assertEquals("IC-705", Json.field(body, "radio"));
        assertEquals("433500000", Json.field(body, "frequency"));
        assertEquals("FM", Json.field(body, "mode"));
        assertEquals("5", Json.field(body, "power"));
    }

    @Test
    public void unknownPowerIsLeftOut() throws IOException {
        new WavelogClient(server.url(), FakeWavelog.KEY).sendRadio("IC-705", 14074000, "PKTUSB", -1);
        assertFalse(server.lastRadioBody.contains("power"));
    }

    @Test
    public void readOnlyKeyIsReported() {
        try {
            new WavelogClient(server.url(), FakeWavelog.READ_ONLY_KEY).sendRadio("IC-705", 14074000, "USB", 5);
            fail();
        } catch (IOException e) {
            assertEquals("HTTP 403: API key does not have write permissions", e.getMessage());
        }
    }

    @Test
    public void apiUrlFromWhatTheUserTypes() {
        assertEquals("https://log.example.com/index.php/api/", WavelogClient.apiUrl("log.example.com"));
        assertEquals("http://10.0.0.5:8086/index.php/api/", WavelogClient.apiUrl("http://10.0.0.5:8086/"));
        assertEquals("https://x.org/wl/index.php/api/", WavelogClient.apiUrl(" https://x.org/wl/index.php "));
    }

    @Test
    public void jsonRoundTrip() {
        String json = Json.object("name", "say \"hi\"\n", "n", 42);
        assertEquals("say \"hi\"\n", Json.field(json, "name"));
        assertEquals("42", Json.field(json, "n"));
    }
}

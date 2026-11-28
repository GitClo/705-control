package sk.sochan.control705.logbook;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import sk.sochan.control705.radio.Mode;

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
        Map<String, Object> body = Json.parseObject(server.lastRadioBody);
        assertEquals("IC-705", Json.string(body, "radio"));
        assertEquals("433500000", Json.string(body, "frequency"));
        assertEquals("FM", Json.string(body, "mode"));
        assertEquals("5", Json.string(body, "power"));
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
    public void stationsOfTheKey() throws IOException {
        List<WavelogClient.Station> stations = new WavelogClient(server.url(), FakeWavelog.KEY).stations();
        assertEquals(1, stations.size());
        assertEquals(1, stations.get(0).id);
        assertEquals("Home (OM0TEST)", stations.get(0).toString());
    }

    @Test
    public void logsAQsoAndReportsADuplicate() throws IOException {
        WavelogClient client = new WavelogClient(server.url(), FakeWavelog.KEY);
        Qso qso = new Qso("om1abc", 0, 433500000, Mode.FM, "", "57", "", "", 5);
        client.logQso(1, qso);
        assertTrue(Json.string(Json.parseObject(server.lastQsoBody), "string").startsWith("<CALL:6>OM1ABC "));
        try {
            client.logQso(1, qso);
            fail();
        } catch (IOException e) {
            assertTrue(e.getMessage(), e.getMessage().startsWith("HTTP 400: Date/Time: "));
            assertTrue(e.getMessage().endsWith("Duplicate for OM0TEST"));
        }
    }

    @Test
    public void foreignStationIsRefused() {
        try {
            new WavelogClient(server.url(), FakeWavelog.KEY).logQso(7, new Qso("OK1XY", 0, 14200000, Mode.USB,
                    "", "", "", "", -1));
            fail();
        } catch (IOException e) {
            assertEquals("HTTP 401: station id does not belong to the API key owner.", e.getMessage());
        }
    }

    @Test
    public void jsonRoundTrip() {
        Map<String, Object> m = Json.parseObject(Json.object("name", "say \"hi\"\n", "n", 42));
        assertEquals("say \"hi\"\n", Json.string(m, "name"));
        assertEquals("42", Json.string(m, "n"));
        assertEquals(Arrays.asList("", "a/b"), Json.parseObject("{\"m\": [\"\", \"a\\/b\"]}").get("m"));
        assertTrue(Json.parseObject("<html>Not found</html>").isEmpty());
    }
}

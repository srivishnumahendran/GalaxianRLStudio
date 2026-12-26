package galaxian.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import galaxian.policy.ScriptedPolicy;
import galaxian.rl.EpisodeRunner;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerUnitTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final List<SessionManager> managers = new ArrayList<>();

    /** Records everything a session sends. */
    static final class FakeOutbox implements GameSession.Outbox {
        final List<JsonNode> frames = new ArrayList<>();
        final List<JsonNode> messages = new ArrayList<>();
        int closedCode = -1;
        String closedReason;

        @Override public boolean offerFrame(String text) { frames.add(parse(text)); return true; }
        @Override public void send(String text) { messages.add(parse(text)); }
        @Override public void close(int code, String reason) { closedCode = code; closedReason = reason; }

        JsonNode last(String type) {
            for (int i = messages.size() - 1; i >= 0; i--) {
                if (type.equals(messages.get(i).path("t").asText())) return messages.get(i);
            }
            return null;
        }

        private static JsonNode parse(String s) {
            try { return JSON.readTree(s); } catch (Exception e) { throw new AssertionError(s, e); }
        }
    }

    private static Config config(String... kv) {
        Map<String, String> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
        return new Config(m);
    }

    private SessionManager manager(Config c, DataStore d) {
        SessionManager m = new SessionManager(c, d);
        m.stop(); // tests drive ticks themselves
        managers.add(m);
        return m;
    }

    @AfterEach
    void stopManagers() {
        managers.forEach(SessionManager::stop);
    }

    private static JsonNode msg(String json) throws Exception {
        return JSON.readTree(json);
    }

    // ------------------------------------------------------------------ config

    @Test
    void configDefaultsAndValidation() {
        Config c = config();
        assertEquals(8080, c.port);
        assertEquals("/galaxian", c.basePath);
        assertEquals(4, c.maxAgentRuns);
        assertEquals("", Config.normaliseBase("/"));
        assertEquals("", Config.normaliseBase(""));
        assertEquals("/a/b", Config.normaliseBase("a/b/"));
        assertThrows(IllegalArgumentException.class, () -> Config.normaliseBase("/../etc"));
        assertThrows(IllegalArgumentException.class, () -> Config.normaliseBase("/a b"));
        assertThrows(IllegalArgumentException.class, () -> config("GRS_MAX_SPEED", "500"));
        assertThrows(NumberFormatException.class, () -> config("GRS_PORT", "eighty"));
    }

    @Test
    void originChecks() {
        Set<String> none = Set.of();
        assertTrue(ServerMain.originAllowed(null, "x:1", null, none, false), "non-browser clients send no Origin");
        assertTrue(ServerMain.originAllowed("http://localhost:8093", "localhost:8093", null, none, false));
        assertTrue(ServerMain.originAllowed("https://example.org", "example.org", null, none, false));
        assertFalse(ServerMain.originAllowed("https://evil.example", "localhost:8093", null, none, false));
        assertFalse(ServerMain.originAllowed("http://localhost:9999", "localhost:8093", null, none, false));
        assertFalse(ServerMain.originAllowed("null", "localhost:8093", null, none, false));
        // Forwarded host only counts behind a trusted proxy.
        assertFalse(ServerMain.originAllowed("https://site.example", "app:8080", "site.example", none, false));
        assertTrue(ServerMain.originAllowed("https://site.example", "app:8080", "site.example", none, true));
        assertTrue(ServerMain.originAllowed("https://other.example", "app:8080", null, Set.of("https://other.example"), false));
    }

    @Test
    void clientAddressIgnoresForwardedForUnlessTrusted() {
        InetSocketAddress remote = new InetSocketAddress("10.0.0.5", 1234);
        assertEquals("10.0.0.5", ServerMain.clientAddress("1.2.3.4", remote, false));
        assertEquals("5.6.7.8", ServerMain.clientAddress("1.2.3.4, 5.6.7.8", remote, true));
        assertEquals("10.0.0.5", ServerMain.clientAddress(null, remote, true));
    }

    // ------------------------------------------------------------------ session protocol

    @Test
    void invalidMessagesAreRejected() throws Exception {
        Config c = config();
        DataStore d = new DataStore(Files.createTempDirectory("grs-empty"));
        SessionManager m = manager(c, d);
        FakeOutbox out = new FakeOutbox();
        GameSession s = new GameSession("t", "a", out, c, d, JSON);
        String[] bad = {
            "{\"t\":\"nope\"}",
            "{\"t\":\"input\",\"m\":1}",                                  // not playing
            "{\"t\":\"start\",\"mode\":\"agent\",\"policy\":\"ppo\"}",     // not bundled here
            "{\"t\":\"start\",\"mode\":\"agent\",\"policy\":\"../../etc/passwd\"}",
            "{\"t\":\"start\",\"mode\":\"agent\",\"policy\":\"random\",\"seed\":-1}",
            "{\"t\":\"start\",\"mode\":\"agent\",\"policy\":\"random\",\"seed\":3000000000}",
            "{\"t\":\"start\",\"mode\":\"agent\",\"policy\":\"random\",\"seed\":1.5}",
            "{\"t\":\"start\",\"mode\":\"replay\",\"id\":\"missing\"}",
            "{\"t\":\"start\",\"mode\":\"shell\"}",
        };
        for (String b : bad) {
            int before = out.messages.size();
            s.onMessage(msg(b), m);
            assertEquals("error", out.messages.get(before).path("t").asText(), b);
        }
        assertEquals(GameSession.Mode.NONE, s.mode());
        s.onMessage(msg("{\"t\":\"start\",\"mode\":\"play\",\"seed\":5}"), m);
        assertEquals("started", out.last("started").path("t").asText());
        for (String b : new String[] {"{\"t\":\"input\",\"m\":8}", "{\"t\":\"input\",\"m\":\"1\"}", "{\"t\":\"speed\",\"v\":2}"}) {
            int before = out.messages.size();
            s.onMessage(msg(b), m);
            assertEquals("error", out.messages.get(before).path("t").asText(), b);
        }
    }

    @Test
    void humanPlayAppliesInputAndAcknowledgesIt() throws Exception {
        Config c = config();
        DataStore d = new DataStore(Files.createTempDirectory("grs-empty"));
        SessionManager m = manager(c, d);
        FakeOutbox out = new FakeOutbox();
        GameSession s = new GameSession("t", "a", out, c, d, JSON);
        s.onMessage(msg("{\"t\":\"start\",\"mode\":\"play\",\"seed\":42}"), m);
        for (int i = 0; i < 10; i++) s.tick();
        double x0 = out.frames.get(out.frames.size() - 1).path("s").path("p").get(0).asDouble();
        s.onMessage(msg("{\"t\":\"input\",\"m\":2,\"q\":7}"), m);
        for (int i = 0; i < 10; i++) s.tick();
        JsonNode f = out.frames.get(out.frames.size() - 1);
        assertEquals(7, f.path("ack").asLong());
        assertEquals(x0 + 30, f.path("s").path("p").get(0).asDouble(), 1e-6, "speed 3 px/frame to the right");
        s.onMessage(msg("{\"t\":\"pause\"}"), m);
        int frames = out.frames.size();
        s.tick();
        assertEquals(frames, out.frames.size(), "no frames while paused");
        assertTrue(out.last("status").path("paused").asBoolean());
    }

    @Test
    void aFireTapShorterThanOneFrameStillFires() throws Exception {
        Config c = config();
        DataStore d = new DataStore(Files.createTempDirectory("grs-empty"));
        SessionManager m = manager(c, d);
        FakeOutbox out = new FakeOutbox();
        GameSession s = new GameSession("t", "a", out, c, d, JSON);
        s.onMessage(msg("{\"t\":\"start\",\"mode\":\"play\",\"seed\":3}"), m);
        s.tick();
        assertEquals(0, out.frames.get(out.frames.size() - 1).path("s").path("p").get(2).asInt());
        s.onMessage(msg("{\"t\":\"input\",\"m\":4,\"q\":1}"), m);
        s.onMessage(msg("{\"t\":\"input\",\"m\":0,\"q\":2}"), m); // released before the next tick
        s.tick();
        assertEquals(1, out.frames.get(out.frames.size() - 1).path("s").path("p").get(2).asInt(), "shot in flight");
    }

    @Test
    void agentRunMatchesBatchEvaluationAndReplayReproduces(@TempDir Path dir) throws Exception {
        EpisodeRunner.Result ref = EpisodeRunner.run(new ScriptedPolicy(), 1000, 4, 18000);
        String replays = "{\"replays\":[{\"id\":\"r1\",\"policy\":\"scripted\",\"label\":\"x\",\"seed\":1000,"
                + "\"actions\":\"" + ref.actions + "\",\"frame_skip\":4,\"max_frames\":18000,\"score\":"
                + ref.metrics.score + ",\"frames\":" + ref.metrics.frames + ",\"recorded\":\"test\"},"
                + "{\"id\":\"bad\",\"policy\":\"scripted\",\"seed\":1000,\"actions\":\"000\",\"frame_skip\":4,"
                + "\"max_frames\":18000,\"score\":999999,\"frames\":5}]}";
        Files.writeString(dir.resolve("replays.json"), replays);
        Config c = config();
        DataStore d = new DataStore(dir);
        assertEquals(1, d.replayIndex().size(), "a replay that does not reproduce is not offered");
        SessionManager m = manager(c, d);

        for (String start : new String[] {
                "{\"t\":\"start\",\"mode\":\"agent\",\"policy\":\"scripted\",\"seed\":1000,\"speed\":8}",
                "{\"t\":\"start\",\"mode\":\"replay\",\"id\":\"r1\",\"speed\":8}"}) {
            FakeOutbox out = new FakeOutbox();
            GameSession s = new GameSession("t", "a", out, c, d, JSON);
            s.onMessage(msg(start), m);
            for (int i = 0; i < 5000 && out.last("ended") == null; i++) s.tick();
            JsonNode ended = out.last("ended");
            assertEquals(ref.metrics.score, ended.path("metrics").path("score").asInt(), start);
            assertEquals(ref.metrics.frames, ended.path("metrics").path("frames").asInt(), start);
            assertFalse(s.isAgentLike(), "a finished run frees its slot");
        }
    }

    @Test
    void agentRunSlotsAreLimited() throws Exception {
        Config c = config("GRS_MAX_AGENT_RUNS", "1");
        DataStore d = new DataStore(Files.createTempDirectory("grs-empty"));
        SessionManager m = manager(c, d);
        FakeOutbox o1 = new FakeOutbox();
        FakeOutbox o2 = new FakeOutbox();
        GameSession s1 = new GameSession("1", "a", o1, c, d, JSON);
        GameSession s2 = new GameSession("2", "b", o2, c, d, JSON);
        m.register(s1);
        m.register(s2);
        s1.onMessage(msg("{\"t\":\"start\",\"mode\":\"agent\",\"policy\":\"random\",\"seed\":1}"), m);
        assertTrue(s1.isAgentLike());
        s2.onMessage(msg("{\"t\":\"start\",\"mode\":\"agent\",\"policy\":\"random\",\"seed\":1}"), m);
        assertEquals("busy", o2.last("error").path("code").asText());
        s1.onMessage(msg("{\"t\":\"stop\"}"), m);
        assertFalse(s1.isAgentLike());
        s2.onMessage(msg("{\"t\":\"start\",\"mode\":\"agent\",\"policy\":\"random\",\"seed\":1}"), m);
        assertEquals("started", o2.last("started").path("t").asText());
    }

    @Test
    void floodingClosesTheConnection() throws Exception {
        Config c = config("GRS_MAX_MESSAGES_PER_SECOND", "5");
        DataStore d = new DataStore(Files.createTempDirectory("grs-empty"));
        SessionManager m = manager(c, d);
        FakeOutbox out = new FakeOutbox();
        GameSession s = new GameSession("t", "a", out, c, d, JSON);
        for (int i = 0; i < 10; i++) s.onMessage(msg("{\"t\":\"ping\"}"), m);
        assertEquals(1008, out.closedCode);
    }

    @Test
    void abandonedSessionsExpire() throws Exception {
        Config c = config();
        DataStore d = new DataStore(Files.createTempDirectory("grs-empty"));
        FakeOutbox out = new FakeOutbox();
        GameSession s = new GameSession("t", "a", out, c, d, JSON);
        long now = System.currentTimeMillis();
        assertFalse(s.expired(now + 1000));
        assertTrue(s.expired(now + (c.pausedTimeoutSeconds + 5) * 1000L), "idle with no game");
        FakeOutbox out2 = new FakeOutbox();
        GameSession s2 = new GameSession("t2", "a", out2, c, d, JSON);
        assertTrue(s2.expired(now + (c.maxSessionMinutes * 60 + 5) * 1000L), "lifetime cap");
    }
}

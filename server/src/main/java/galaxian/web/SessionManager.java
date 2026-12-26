package galaxian.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.javalin.websocket.WsContext;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Owns all live sessions and the single 60 Hz simulation tick. Enforces the configured bounds:
 * total sessions, sessions per address, concurrent agent runs/replays, inactivity and lifetime.
 */
final class SessionManager {
    private static final Logger LOG = LoggerFactory.getLogger(SessionManager.class);
    private static final long TICK_NANOS = 1_000_000_000L / 60;
    static final int MAX_PENDING_FRAMES = 3;
    static final int MAX_PENDING_TOTAL = 256;

    private final Config config;
    private final DataStore data;
    private final ObjectMapper json = new ObjectMapper();
    /** Keyed by the WebSocket context (or, in tests, by the session itself). */
    private final Map<Object, GameSession> sessions = new ConcurrentHashMap<>();
    private final ScheduledExecutorService ticker;
    private final AtomicLong ticks = new AtomicLong();
    private final AtomicLong tickNanosTotal = new AtomicLong();
    private final AtomicLong tickNanosMax = new AtomicLong();
    private final AtomicLong framesDropped = new AtomicLong();
    private final AtomicLong sessionsOpened = new AtomicLong();
    private final AtomicLong sessionsRejected = new AtomicLong();

    SessionManager(Config config, DataStore data) {
        this.config = config;
        this.data = data;
        this.ticker = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "sim-tick");
            t.setDaemon(true);
            return t;
        });
        ticker.scheduleAtFixedRate(this::tick, TICK_NANOS, TICK_NANOS, TimeUnit.NANOSECONDS);
    }

    void stop() {
        ticker.shutdownNow();
    }

    // ------------------------------------------------------------------ WebSocket events

    void onConnect(WsContext ctx, String address) {
        if (sessions.size() >= config.maxSessions) {
            reject(ctx, "busy", "the server is at its limit of " + config.maxSessions + " connections; try again shortly");
            return;
        }
        long fromAddress = sessions.values().stream().filter(s -> s.address.equals(address)).count();
        if (fromAddress >= config.maxSessionsPerAddress) {
            reject(ctx, "busy", "too many connections from this address");
            return;
        }
        GameSession.Outbox outbox = new SerialOutbox(ctx, framesDropped);
        GameSession s = new GameSession(UUID.randomUUID().toString().substring(0, 8), address, outbox, config, data, json);
        sessions.put(ctx, s);
        sessionsOpened.incrementAndGet();
        s.hello(limits());
    }

    private void reject(WsContext ctx, String code, String message) {
        sessionsRejected.incrementAndGet();
        try {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("t", "error");
            m.put("code", code);
            m.put("message", message);
            ctx.send(json.writeValueAsString(m));
            ctx.closeSession(1013, "busy");
        } catch (Exception ignored) {
            // client gone
        }
    }

    /** Registers a session without a socket (unit tests). */
    void register(GameSession s) {
        sessions.put(s, s);
    }

    void onMessage(WsContext ctx, String text) {
        GameSession s = sessions.get(ctx);
        if (s == null) {
            return;
        }
        JsonNode msg;
        try {
            msg = json.readTree(text);
        } catch (Exception e) {
            s.error("invalid", "message is not valid JSON");
            return;
        }
        if (msg == null || !msg.isObject()) {
            s.error("invalid", "message must be a JSON object");
            return;
        }
        s.onMessage(msg, this);
    }

    void onClose(WsContext ctx) {
        sessions.remove(ctx);
    }

    /** Agent runs and replays are limited because they can run faster than real time. */
    boolean reserveAgentRun(GameSession requester) {
        synchronized (this) {
            long running = sessions.values().stream().filter(s -> s != requester && s.isAgentLike()).count();
            if (running >= config.maxAgentRuns) {
                return false;
            }
            requester.reserveAgentSlot();
            return true;
        }
    }

    // ------------------------------------------------------------------ tick

    private void tick() {
        long t0 = System.nanoTime();
        try {
            for (GameSession s : sessions.values()) {
                try {
                    s.tick();
                } catch (RuntimeException e) {
                    LOG.error("session {} failed; closing it", s.id, e);
                    s.fail();
                }
            }
            long n = ticks.incrementAndGet();
            if (n % 60 == 0) {
                long now = System.currentTimeMillis();
                sessions.entrySet().removeIf(e -> e.getValue().expired(now));
            }
        } catch (Throwable e) {
            LOG.error("tick failed", e); // never let the scheduled task die
        }
        long dt = System.nanoTime() - t0;
        tickNanosTotal.addAndGet(dt);
        tickNanosMax.accumulateAndGet(dt, Math::max);
    }

    // ------------------------------------------------------------------ status

    Map<String, Object> limits() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("maxSessions", config.maxSessions);
        m.put("maxAgentRuns", config.maxAgentRuns);
        m.put("inputIdleSeconds", config.inputIdleSeconds);
        m.put("pausedTimeoutSeconds", config.pausedTimeoutSeconds);
        m.put("maxSessionMinutes", config.maxSessionMinutes);
        m.put("maxSpeed", config.maxSpeed);
        m.put("agentMaxFrames", GameSession.AGENT_MAX_FRAMES);
        m.put("humanMaxFrames", config.humanMaxFrames);
        return m;
    }

    Map<String, Object> stats() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sessions", sessions.size());
        m.put("agentRuns", sessions.values().stream().filter(GameSession::isAgentLike).count());
        m.put("playing", sessions.values().stream().filter(s -> s.mode() == GameSession.Mode.PLAY).count());
        long n = Math.max(1, ticks.get());
        m.put("ticks", ticks.get());
        m.put("tickMeanMicros", tickNanosTotal.get() / n / 1000);
        m.put("tickMaxMicros", tickNanosMax.get() / 1000);
        m.put("framesDropped", framesDropped.get());
        m.put("sessionsOpened", sessionsOpened.get());
        m.put("sessionsRejected", sessionsRejected.get());
        return m;
    }

    int size() {
        return sessions.size();
    }
}

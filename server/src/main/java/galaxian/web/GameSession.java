package galaxian.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import galaxian.policy.Policy;
import galaxian.rl.FrameDriver;
import galaxian.sim.Action;
import galaxian.sim.EpisodeMetrics;
import galaxian.sim.GalaxianSim;
import galaxian.sim.SimEvent;
import galaxian.sim.Snapshot;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * One browser connection. Holds at most one running game: human play, a live agent episode or a
 * saved replay. All state is in memory and temporary: it disappears when the connection closes
 * or the server restarts. Mutations happen under the session's lock (WebSocket threads and the
 * tick thread).
 */
final class GameSession {
    enum Mode { NONE, PLAY, AGENT, REPLAY }

    static final int AGENT_FRAME_SKIP = 4;
    static final int AGENT_MAX_FRAMES = 18000;
    private static final double[] SPEEDS = {0.5, 1, 2, 4, 8};

    final String id;
    final String address;
    final long createdAt;
    private final Outbox outbox;
    private final Config config;
    private final DataStore data;
    private final ObjectMapper json;

    private Mode mode = Mode.NONE;
    private GalaxianSim playSim;
    private FrameDriver driver;
    private String policyId;
    private String replayId;
    private long seed;
    private double speed = 1;
    private long tickCounter;
    private boolean paused;
    private boolean ended;
    private int inputMask;
    /** A FIRE press is kept until a tick applies it, so a tap shorter than one frame still fires. */
    private boolean fireLatch;
    private long inputSeq;
    private long lastInputAt;
    private long idleSince;
    private long lastMessageAt;
    private int messagesThisSecond;
    private long messageWindowStart;
    private final List<String> pendingCues = new ArrayList<>();
    private String pausedReason;
    private volatile boolean agentSlot;

    /** Non-blocking delivery to the client. */
    interface Outbox {
        /** Game frame; dropped (returns false) when the client is behind, so slow links skip frames. */
        boolean offerFrame(String text);
        /** Control message; always queued (a hopelessly backed-up client is disconnected instead). */
        void send(String text);
        void close(int code, String reason);
    }

    GameSession(String id, String address, Outbox outbox, Config config, DataStore data, ObjectMapper json) {
        this.id = id;
        this.address = address;
        this.outbox = outbox;
        this.config = config;
        this.data = data;
        this.json = json;
        this.createdAt = System.currentTimeMillis();
        this.lastMessageAt = createdAt;
        this.idleSince = createdAt;
    }

    synchronized Mode mode() {
        return mode;
    }

    /**
     * True while an agent run or replay is active or reserved. Volatile and lock-free on purpose:
     * SessionManager reads it for every session while holding its own lock, and a session that holds
     * its lock calls into SessionManager, so taking session locks there could deadlock.
     */
    boolean isAgentLike() {
        return agentSlot;
    }

    /** Called by SessionManager under its lock, so reservation and counting are atomic. */
    void reserveAgentSlot() {
        agentSlot = true;
    }

    private void updateAgentSlot() {
        agentSlot = (mode == Mode.AGENT || mode == Mode.REPLAY) && !ended;
    }

    // ------------------------------------------------------------------ client messages

    /** Handles one client message (errors are reported to the client as {"t":"error"}). */
    synchronized void onMessage(JsonNode msg, SessionManager manager) {
        long now = System.currentTimeMillis();
        lastMessageAt = now;
        if (now - messageWindowStart >= 1000) {
            messageWindowStart = now;
            messagesThisSecond = 0;
        }
        if (++messagesThisSecond > config.maxMessagesPerSecond) {
            outbox.close(1008, "rate limit");
            return;
        }
        String t = msg.path("t").asText("");
        switch (t) {
            case "ping":
                outbox.send("{\"t\":\"pong\"}");
                break;
            case "start":
                start(msg, manager);
                break;
            case "input":
                if (mode != Mode.PLAY) {
                    error("invalid", "input is only accepted during play");
                    return;
                }
                int m = msg.path("m").asInt(-1);
                if (!msg.path("m").isInt() || m < 0 || m > Action.VALID_MASK) {
                    error("invalid", "input mask must be an integer 0-7");
                    return;
                }
                inputMask = m;
                fireLatch |= (m & Action.FIRE) != 0;
                inputSeq = msg.path("q").asLong(0);
                lastInputAt = now;
                if (paused && "idle".equals(pausedReason)) {
                    resume();
                }
                break;
            case "pause":
                if (mode != Mode.NONE && !ended && !paused) {
                    pause("user");
                }
                break;
            case "resume":
                if (paused) {
                    resume();
                }
                break;
            case "restart":
                if (ended && (mode == Mode.AGENT || mode == Mode.REPLAY) && !manager.reserveAgentRun(this)) {
                    error("busy", "all " + config.maxAgentRuns + " agent run slots are in use; try again shortly");
                    return;
                }
                restart();
                break;
            case "speed":
                double v = msg.path("v").asDouble(-1);
                boolean okSpeed = false;
                for (double s : SPEEDS) {
                    if (s == v && s <= config.maxSpeed) {
                        okSpeed = true;
                    }
                }
                if (mode == Mode.PLAY || !okSpeed) {
                    error("invalid", "speed must be one of 0.5, 1, 2, 4, 8 and only applies to agent runs and replays");
                    return;
                }
                speed = v;
                status();
                break;
            case "stop":
                stopGame();
                break;
            default:
                error("invalid", "unknown message type");
        }
    }

    private void start(JsonNode msg, SessionManager manager) {
        String m = msg.path("mode").asText("");
        Long requestedSeed = null;
        if (msg.has("seed") && !msg.get("seed").isNull()) {
            JsonNode s = msg.get("seed");
            if (!s.canConvertToLong() || !s.isIntegralNumber() || s.asLong() < 0 || s.asLong() > Integer.MAX_VALUE) {
                error("invalid", "seed must be an integer between 0 and 2147483647");
                return;
            }
            requestedSeed = s.asLong();
        }
        long newSeed = requestedSeed != null ? requestedSeed : ThreadLocalRandom.current().nextInt(0, Integer.MAX_VALUE);
        switch (m) {
            case "play":
                resetState();
                mode = Mode.PLAY;
                seed = newSeed;
                playSim = new GalaxianSim(seed);
                speed = 1;
                lastInputAt = System.currentTimeMillis();
                break;
            case "agent": {
                String pid = msg.path("policy").asText("");
                Policy p = data.newPolicy(pid);
                if (p == null) {
                    error("invalid", "unknown or unavailable policy");
                    return;
                }
                if (!manager.reserveAgentRun(this)) {
                    error("busy", "all " + config.maxAgentRuns + " agent run slots are in use; try again shortly");
                    return;
                }
                resetState();
                mode = Mode.AGENT;
                policyId = pid;
                seed = newSeed;
                driver = FrameDriver.live(p, AGENT_FRAME_SKIP, AGENT_MAX_FRAMES);
                driver.reset(seed);
                speed = clampSpeed(msg.path("speed").asDouble(1));
                break;
            }
            case "replay": {
                DataStore.Replay r = data.replay(msg.path("id").asText(""));
                if (r == null) {
                    error("invalid", "unknown replay");
                    return;
                }
                if (!manager.reserveAgentRun(this)) {
                    error("busy", "all " + config.maxAgentRuns + " agent run slots are in use; try again shortly");
                    return;
                }
                resetState();
                mode = Mode.REPLAY;
                replayId = r.id;
                policyId = r.policy;
                seed = r.seed;
                Policy explainer = data.newPolicy(r.policy);
                driver = FrameDriver.replay(r.actions, explainer, r.frameSkip, r.maxFrames);
                driver.reset(seed);
                speed = clampSpeed(msg.path("speed").asDouble(1));
                break;
            }
            default:
                error("invalid", "mode must be play, agent or replay");
                return;
        }
        Map<String, Object> started = new LinkedHashMap<>();
        started.put("t", "started");
        started.put("mode", mode.name().toLowerCase(Locale.ROOT));
        started.put("seed", seed);
        started.put("speed", speed);
        if (mode == Mode.AGENT || mode == Mode.REPLAY) {
            started.put("policy", policyId);
            started.put("trained", "ppo".equals(policyId));
            started.put("frameSkip", AGENT_FRAME_SKIP);
            started.put("maxFrames", AGENT_MAX_FRAMES);
        } else {
            started.put("maxFrames", config.humanMaxFrames);
        }
        if (mode == Mode.REPLAY) {
            DataStore.Replay r = data.replay(replayId);
            started.put("replay", replayId);
            started.put("recorded", r.recorded);
            started.put("recordedScore", r.score);
        }
        updateAgentSlot();
        send(started);
    }

    private double clampSpeed(double v) {
        for (double s : SPEEDS) {
            if (s == v && s <= config.maxSpeed) {
                return v;
            }
        }
        return 1;
    }

    private void resetState() {
        playSim = null;
        driver = null;
        policyId = null;
        replayId = null;
        paused = false;
        pausedReason = null;
        ended = false;
        inputMask = 0;
        fireLatch = false;
        tickCounter = 0;
        pendingCues.clear();
    }

    private void restart() {
        switch (mode) {
            case PLAY:
                playSim = new GalaxianSim(seed);
                break;
            case AGENT:
            case REPLAY:
                driver.reset(seed);
                break;
            default:
                return;
        }
        ended = false;
        paused = false;
        pausedReason = null;
        inputMask = 0;
        lastInputAt = System.currentTimeMillis();
        pendingCues.clear();
        updateAgentSlot();
        status();
    }

    private void stopGame() {
        resetState();
        mode = Mode.NONE;
        idleSince = System.currentTimeMillis();
        updateAgentSlot();
        status();
    }

    private void pause(String reason) {
        paused = true;
        pausedReason = reason;
        idleSince = System.currentTimeMillis();
        status();
    }

    private void resume() {
        paused = false;
        pausedReason = null;
        lastInputAt = System.currentTimeMillis();
        status();
    }

    // ------------------------------------------------------------------ tick

    /** Called by the tick thread at 60 Hz. */
    synchronized void tick() {
        if (mode == Mode.NONE || paused || ended) {
            return;
        }
        tickCounter++;
        long now = System.currentTimeMillis();
        if (mode == Mode.PLAY) {
            if (now - lastInputAt > config.inputIdleSeconds * 1000L && playSim.getPhase() == GalaxianSim.Phase.PLAYING
                    && !playSim.isTerminated()) {
                pause("idle");
                return;
            }
            playSim.step(inputMask | (fireLatch ? Action.FIRE : 0));
            fireLatch = false;
            collectCues(playSim);
            boolean over = playSim.getPhase() == GalaxianSim.Phase.GAME_OVER
                    || (!playSim.isTerminated() && playSim.getFrame() >= config.humanMaxFrames);
            sendFrame(playSim, null, -1);
            if (over) {
                end(playSim.isTerminated() ? "game_over" : "time_limit", playSim.getMetrics());
            }
            return;
        }
        int steps;
        if (speed < 1) {
            steps = tickCounter % 2 == 0 ? 1 : 0;
        } else {
            steps = (int) speed;
        }
        for (int i = 0; i < steps; i++) {
            driver.stepFrame();
            collectCues(driver.sim());
            if (driver.truncated() || driver.sim().getPhase() == GalaxianSim.Phase.GAME_OVER) {
                break;
            }
        }
        if (steps > 0) {
            sendFrame(driver.sim(), driver.lastProbabilities(), driver.lastAction());
        }
        if (driver.truncated()) {
            end("truncated", driver.sim().getMetrics());
        } else if (driver.sim().getPhase() == GalaxianSim.Phase.GAME_OVER) {
            end("game_over", driver.sim().getMetrics());
        }
    }

    private void collectCues(GalaxianSim sim) {
        for (SimEvent ev : sim.getEvents()) {
            String c;
            switch (ev.type) {
                case PLAYER_FIRE: c = "FIRE"; break;
                case ENEMY_KILLED: c = ev.diving && ev.enemyType == galaxian.sim.EnemyType.FLAGSHIP ? "KILL_FLAG" : "KILL"; break;
                case ENEMY_DIVE: c = "DIVE"; break;
                case PLAYER_HIT_BY_BULLET:
                case PLAYER_HIT_BY_ENEMY: c = "DEATH"; break;
                case LEVEL_START: c = "LEVEL"; break;
                case GAME_OVER: c = "GAMEOVER"; break;
                default: c = null;
            }
            if (c != null && pendingCues.size() < 32) {
                pendingCues.add(c);
            }
        }
    }

    private void sendFrame(GalaxianSim sim, float[] probs, int action) {
        StringBuilder sb = new StringBuilder(2000);
        sb.append("{\"t\":\"frame\",\"s\":");
        Snapshot.append(sim, sb);
        sb.append(",\"cues\":[");
        for (int i = 0; i < pendingCues.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append('"').append(pendingCues.get(i)).append('"');
        }
        sb.append(']');
        if (probs != null) {
            sb.append(",\"pi\":[");
            for (int i = 0; i < probs.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(Math.round(probs[i] * 1000) / 1000.0);
            }
            sb.append("],\"a\":").append(action);
        }
        if (mode == Mode.PLAY) {
            sb.append(",\"ack\":").append(inputSeq);
        } else if (driver != null) {
            sb.append(",\"d\":").append(driver.decisions());
            if (mode == Mode.REPLAY && driver.replayDiverged()) {
                sb.append(",\"diverged\":true");
            }
        }
        sb.append('}');
        if (outbox.offerFrame(sb.toString())) {
            pendingCues.clear(); // otherwise keep cues for the next frame that gets through
        }
    }

    private void end(String reason, EpisodeMetrics metrics) {
        ended = true;
        updateAgentSlot();
        idleSince = System.currentTimeMillis();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("t", "ended");
        m.put("reason", reason);
        m.put("mode", mode.name().toLowerCase(Locale.ROOT));
        m.put("policy", policyId);
        m.put("seed", seed);
        if (mode == Mode.REPLAY) {
            m.put("replay", replayId);
        }
        m.put("metrics", metrics.toMap());
        send(m);
    }

    /** Ends the session after an internal error (reported once, then the connection is closed). */
    synchronized void fail() {
        mode = Mode.NONE;
        resetState();
        updateAgentSlot();
        error("internal", "the game stopped because of a server error");
        outbox.close(1011, "server error");
    }

    /** Housekeeping, once per second: closes abandoned sessions. */
    synchronized boolean expired(long now) {
        if (now - createdAt > config.maxSessionMinutes * 60_000L) {
            outbox.close(1000, "session time limit");
            return true;
        }
        boolean inactive = mode == Mode.NONE || paused || ended;
        if (inactive && now - Math.max(idleSince, lastMessageAt) > config.pausedTimeoutSeconds * 1000L) {
            outbox.close(1000, "inactive");
            return true;
        }
        return false;
    }

    private void status() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("t", "status");
        m.put("mode", mode.name().toLowerCase(Locale.ROOT));
        m.put("paused", paused);
        if (pausedReason != null) {
            m.put("reason", pausedReason);
        }
        m.put("speed", speed);
        m.put("ended", ended);
        send(m);
    }

    void hello(Map<String, Object> limits) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("t", "hello");
        m.put("session", id);
        m.put("limits", limits);
        send(m);
    }

    void error(String code, String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("t", "error");
        m.put("code", code);
        m.put("message", message);
        send(m);
    }

    private void send(Map<String, Object> m) {
        try {
            outbox.send(json.writeValueAsString(m));
        } catch (Exception e) {
            outbox.close(1011, "encoding error");
        }
    }
}

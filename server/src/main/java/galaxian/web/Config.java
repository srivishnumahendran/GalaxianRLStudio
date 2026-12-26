package galaxian.web;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;

/** Runtime configuration from environment variables (nothing is baked into the image). */
public final class Config {
    public final int port;
    /** Public path prefix without trailing slash, e.g. "/galaxian"; "" when served at the root. */
    public final String basePath;
    public final int maxSessions;
    public final int maxAgentRuns;
    public final int maxSessionsPerAddress;
    /** A playing human session with no input for this long is auto-paused. */
    public final int inputIdleSeconds;
    /** A paused, finished or idle session is closed after this long. */
    public final int pausedTimeoutSeconds;
    /** Hard cap on any connection's lifetime. */
    public final int maxSessionMinutes;
    /** Dead-connection detection (clients ping every 15 s). */
    public final int socketIdleSeconds;
    public final int maxMessagesPerSecond;
    public final int maxSpeed;
    /** Episode bound for human play (frames); agent runs use the evaluation limit. */
    public final int humanMaxFrames;
    /** Optional external data directory (policy, results, replays); otherwise the bundled copy. */
    public final Path dataDir;
    /** Comma-separated allowed WebSocket origins; empty = same host as the request only. */
    public final String allowedOrigins;
    public final boolean trustProxy;

    public Config(Map<String, String> env) {
        port = intVal(env, "GRS_PORT", 8080, 1, 65535);
        basePath = normaliseBase(env.getOrDefault("GRS_BASE_PATH", "/galaxian"));
        maxSessions = intVal(env, "GRS_MAX_SESSIONS", 16, 1, 1000);
        maxAgentRuns = intVal(env, "GRS_MAX_AGENT_RUNS", 4, 0, 1000);
        maxSessionsPerAddress = intVal(env, "GRS_MAX_SESSIONS_PER_ADDRESS", 4, 1, 1000);
        inputIdleSeconds = intVal(env, "GRS_INPUT_IDLE_SECONDS", 60, 5, 3600);
        pausedTimeoutSeconds = intVal(env, "GRS_PAUSED_TIMEOUT_SECONDS", 300, 10, 86400);
        maxSessionMinutes = intVal(env, "GRS_MAX_SESSION_MINUTES", 30, 1, 1440);
        socketIdleSeconds = intVal(env, "GRS_SOCKET_IDLE_SECONDS", 45, 5, 3600);
        maxMessagesPerSecond = intVal(env, "GRS_MAX_MESSAGES_PER_SECOND", 120, 5, 10000);
        maxSpeed = intVal(env, "GRS_MAX_SPEED", 8, 1, 64);
        humanMaxFrames = intVal(env, "GRS_HUMAN_MAX_FRAMES", 60 * 60 * 20, 600, 60 * 60 * 120);
        String dd = env.get("GRS_DATA_DIR");
        dataDir = dd == null || dd.isBlank() ? null : Paths.get(dd);
        allowedOrigins = env.getOrDefault("GRS_ALLOWED_ORIGINS", "");
        trustProxy = Boolean.parseBoolean(env.getOrDefault("GRS_TRUST_PROXY", "false"));
    }

    static String normaliseBase(String raw) {
        String b = raw == null ? "" : raw.trim();
        if (b.isEmpty() || b.equals("/")) {
            return "";
        }
        if (!b.matches("^/?[A-Za-z0-9._~-]+(/[A-Za-z0-9._~-]+)*/?$") || b.matches("(^|.*/)\\.+(/.*|$)")) {
            throw new IllegalArgumentException("GRS_BASE_PATH must be a simple path like /galaxian");
        }
        if (!b.startsWith("/")) {
            b = "/" + b;
        }
        if (b.endsWith("/")) {
            b = b.substring(0, b.length() - 1);
        }
        return b;
    }

    private static int intVal(Map<String, String> env, String key, int def, int min, int max) {
        String v = env.get(key);
        if (v == null || v.isBlank()) {
            return def;
        }
        int n = Integer.parseInt(v.trim());
        if (n < min || n > max) {
            throw new IllegalArgumentException(key + " must be between " + min + " and " + max);
        }
        return n;
    }
}

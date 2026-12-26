package galaxian.web;

import io.javalin.Javalin;
import io.javalin.http.HttpStatus;
import io.javalin.http.staticfiles.Location;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Galaxian RL Studio web server: static UI, small JSON API and the game WebSocket. */
public final class ServerMain {
    private static final Logger LOG = LoggerFactory.getLogger(ServerMain.class);
    public static final String PRODUCT = "Galaxian RL Studio";

    private ServerMain() {}

    public static void main(String[] args) {
        Config config = new Config(System.getenv());
        Javalin app = create(config);
        Runtime.getRuntime().addShutdownHook(new Thread(app::stop, "shutdown"));
        app.start(config.port);
        LOG.info("{} {} listening on :{} at '{}/'", PRODUCT, version(), config.port, config.basePath);
    }

    static String version() {
        String v = ServerMain.class.getPackage().getImplementationVersion();
        String build = System.getenv("GRS_BUILD_COMMIT");
        return (v != null ? v : "dev") + (build != null && !build.isBlank() ? "+" + build : "");
    }

    public static Javalin create(Config config) {
        DataStore data = new DataStore(config.dataDir);
        SessionManager sessions = new SessionManager(config, data);
        String base = config.basePath;
        Set<String> allowedOrigins = Arrays.stream(config.allowedOrigins.split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).collect(Collectors.toSet());

        Javalin app = Javalin.create(cfg -> {
            cfg.startup.showJavalinBanner = false;
            cfg.router.ignoreTrailingSlashes = false; // "/galaxian" and "/galaxian/" are different routes
            cfg.http.maxRequestSize = 16_384L;
            cfg.staticFiles.add(sf -> {
                sf.hostedPath = base.isEmpty() ? "/" : base;
                sf.directory = "/public";
                sf.location = Location.CLASSPATH;
                sf.headers = Map.of("Cache-Control", "no-cache");
            });
            cfg.jetty.modifyWebSocketServletFactory(f -> {
                f.setMaxTextMessageSize(1024);
                f.setMaxBinaryMessageSize(1024);
                f.setIdleTimeout(Duration.ofSeconds(config.socketIdleSeconds));
            });
            cfg.events.serverStopping(sessions::stop);

            cfg.routes.before(ctx -> {
                ctx.header("X-Content-Type-Options", "nosniff");
                ctx.header("Referrer-Policy", "no-referrer");
                ctx.header("X-Frame-Options", "DENY");
                ctx.header("Content-Security-Policy", "default-src 'self'; img-src 'self' data:; media-src 'self'; "
                        + "connect-src 'self' ws: wss:; style-src 'self'; script-src 'self'; object-src 'none'; "
                        + "base-uri 'self'; frame-ancestors 'none'");
            });

            // Redirect the bare prefix (and the site root, when mounted under a prefix) to the app.
            if (!base.isEmpty()) {
                cfg.routes.get(base, ctx -> ctx.redirect(base + "/", HttpStatus.MOVED_PERMANENTLY));
                cfg.routes.get("/", ctx -> ctx.redirect(base + "/", HttpStatus.FOUND));
            }

            cfg.routes.get(base + "/api/health", ctx -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("status", "ok");
                m.put("product", PRODUCT);
                m.put("version", version());
                m.put("sessions", sessions.size());
                ctx.json(m);
            });
            cfg.routes.get(base + "/api/ready", ctx -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("ready", true);
                m.put("trainedPolicy", data.ppoAvailable());
                m.put("replays", data.replayIndex().size());
                ctx.json(m);
            });
            cfg.routes.get(base + "/api/info", ctx -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("product", PRODUCT);
                m.put("version", version());
                m.put("policies", data.policies());
                m.put("replays", data.replayIndex());
                m.put("limits", sessions.limits());
                ctx.json(m);
            });
            cfg.routes.get(base + "/api/results", ctx -> ctx.contentType("application/json").result(data.resultsJson()));
            cfg.routes.get(base + "/api/stats", ctx -> ctx.json(sessions.stats()));

            cfg.routes.ws(base + "/ws", ws -> {
                ws.onConnect(ctx -> {
                    if (!originAllowed(ctx.header("Origin"), ctx.header("Host"), ctx.header("X-Forwarded-Host"),
                            allowedOrigins, config.trustProxy)) {
                        ctx.closeSession(1008, "origin not allowed");
                        return;
                    }
                    sessions.onConnect(ctx, clientAddress(ctx.header("X-Forwarded-For"),
                            ctx.session.getRemoteSocketAddress(), config.trustProxy));
                });
                ws.onMessage(ctx -> sessions.onMessage(ctx, ctx.message()));
                ws.onClose(sessions::onClose);
                ws.onError(sessions::onClose);
            });

            cfg.routes.exception(IllegalArgumentException.class, (e, ctx) -> ctx.status(400).json(Map.of("error", "bad request")));
        });
        return app;
    }

    /** WebSocket connections must come from the page itself (or an explicitly allowed origin). */
    static boolean originAllowed(String origin, String host, String forwardedHost, Set<String> allowed, boolean trustProxy) {
        if (origin == null) {
            return true; // non-browser clients (tests, tools) send no Origin; browsers always do
        }
        if (allowed.contains(origin)) {
            return true;
        }
        String h = trustProxy && forwardedHost != null ? forwardedHost : host;
        try {
            URI u = URI.create(origin);
            if (u.getHost() == null || h == null) {
                return false;
            }
            String originHost = u.getHost() + (u.getPort() > 0 ? ":" + u.getPort() : "");
            return h.equalsIgnoreCase(originHost) || h.equalsIgnoreCase(u.getHost());
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    static String clientAddress(String forwardedFor, SocketAddress remote, boolean trustProxy) {
        if (trustProxy && forwardedFor != null && !forwardedFor.isBlank()) {
            // The last entry is the one added by our own reverse proxy; earlier entries come from the
            // client and could be forged to dodge the per-address limit.
            String[] parts = forwardedFor.split(",");
            return parts[parts.length - 1].trim();
        }
        if (remote instanceof InetSocketAddress) {
            return ((InetSocketAddress) remote).getAddress().getHostAddress();
        }
        return String.valueOf(remote);
    }
}

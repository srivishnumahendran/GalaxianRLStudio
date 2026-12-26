# Architecture

```
 browser (vanilla JS, canvas)                 server (Java 21, Javalin 7 / Jetty 12)
 ┌──────────────────────────┐   WebSocket    ┌─────────────────────────────────────────────┐
 │ Play · Watch · Compare   │ ─────────────▶ │ SessionManager: one 60 Hz tick thread       │
 │ draws snapshots with the │  input masks,  │  └ GameSession per connection (in memory)    │
 │ original sprites/sounds  │  start/pause…  │     ├ PLAY:   GalaxianSim + your key mask    │
 │                          │ ◀───────────── │     ├ AGENT:  FrameDriver + Policy           │
 │                          │  frames (JSON) │     └ REPLAY: FrameDriver + recorded actions │
 └──────────────────────────┘                │ DataStore: policy.json, results.json,        │
          ▲  static files, /api/*            │            replays.json (read-only)          │
          └──────────────────────────────────┤ engine/ (galaxian.sim, galaxian.policy)      │
                                             └─────────────────────────────────────────────┘
 offline only:  rl/ (Python, PyTorch, SB3) ──pipe──▶ EnvServer (same engine jar)
```

## Modules

| Path | Role | Runtime dependencies |
|---|---|---|
| `engine/` | Headless simulation, observation, policies (random, scripted, no-op, exported MLP), RL bridge (`GalaxianEnv`, `EnvServer`, `EpisodeRunner`, `FrameDriver`, `Cli`). Includes Slick2D geometry classes, copied unchanged. | None (JDK 11+) |
| `server/` | HTTP and WebSocket server, sessions, limits, static frontend, bundled release data. | Javalin, Jetty, Jackson, slf4j-simple (JDK 17+; the image uses 21) |
| `web/` | Frontend: `index.html`, `css/app.css`, `js/{main,render,net,audio,compare}.js`. No build step, no framework. | None |
| `rl/` | Training and evaluation (Python). Never needed at runtime. | `rl/requirements-train.txt` |
| `release/` | Released artefacts: exported policy, results, replays, checkpoint, hashes. | None |
| `tools/fidelity/` | Original-vs-port comparison harness. | JDK, perl |
| `src/`, `resources/`, `slick2D/`, `lwjgl-2.9.3/` | The original game, kept unchanged. | Slick2D/LWJGL (desktop) |

## Request flow

* **Static files.** `GET /galaxian/…` serves `web/` and `resources/` (as `assets/`) from the jar, with
  `Cache-Control: no-cache`. `GET /galaxian` redirects to `/galaxian/` (301), and `GET /` redirects
  to `/galaxian/` (302) when the app has a prefix.
* **API.** `GET api/health` (liveness), `api/ready`, `api/info` (policies, replays, limits),
  `api/results` (the release `results.json`) and `api/stats` (session counts, tick timing, dropped
  frames).
* **WebSocket.** `ws` carries JSON messages. Client to server: `start {mode: play|agent|replay, policy,
  seed, id, speed}`, `input {m, q}`, `pause`, `resume`, `restart`, `speed {v}`, `stop`, `ping`. Server
  to client: `hello`, `started`, `frame {s: snapshot, cues, pi, a, ack|d}`, `status`, `ended {metrics}`,
  `error {code, message}` and `pong`.

No request starts a process. Each session's state lives in memory, and one scheduled thread steps
every session at 60 Hz: agent runs take 1 frame per tick at 1× and up to 8 frames per tick at 8×.
Frames go out through a per-session serial outbox that keeps at most one write in flight and two
queued frames. A slow client skips frames instead of building a backlog, and a client with more
than 256 pending messages is disconnected.

## Limits and safety

| Limit | Default | Setting |
|---|---|---|
| Concurrent connections | 16 | `GRS_MAX_SESSIONS` |
| Connections per address | 4 | `GRS_MAX_SESSIONS_PER_ADDRESS` |
| Concurrent agent runs and replays | 4 | `GRS_MAX_AGENT_RUNS` |
| Session lifetime | 30 min | `GRS_MAX_SESSION_MINUTES` |
| Auto-pause without input (play) | 60 s | `GRS_INPUT_IDLE_SECONDS` |
| Close when paused, ended or idle | 300 s | `GRS_PAUSED_TIMEOUT_SECONDS` |
| Socket idle timeout (pings every 15 s) | 45 s | `GRS_SOCKET_IDLE_SECONDS` |
| Messages per second per connection | 120 | `GRS_MAX_MESSAGES_PER_SECOND` |
| WebSocket message size | 1 KiB | fixed |
| HTTP request size | 16 KiB | fixed |
| Agent speed | ≤ 8× | `GRS_MAX_SPEED` |
| Agent episode | 18,000 frames (5 min of game time) | fixed (protocol) |
| Human game | 72,000 frames (20 min) | `GRS_HUMAN_MAX_FRAMES` |
| Replay size | release files only (~4.5 KB of actions each) | fixed |

Clients choose only from fixed lists: a policy id (`ppo`, `scripted`, `random`, `noop`), a replay id
from `replays.json`, a seed (an integer in 0–2³¹−1) and a speed from {0.5, 1, 2, 4, 8}. No path, model
file, command or code is accepted from a request. Replays are verified by re-simulation when the
server starts, and a replay that does not reproduce is not offered. WebSocket upgrades are accepted
only from the page's own origin, unless extra origins are configured. Responses carry a strict CSP
(`script-src 'self'`, `style-src 'self'`, no inline code), `X-Frame-Options: DENY`, `nosniff` and
`no-referrer`.

## Temporary vs persistent state

* **Temporary:** every game session, including play, agent runs and replays in progress. A session
  ends when its connection closes, when a limit is reached or when the server restarts. Nothing is
  written to disk.
* **Persistent (read-only, shipped with the build):** `policy.json`, `results.json`, `replays.json` and
  the static files.
* **In the browser only:** your best score (`localStorage`, key `grs.best.v1`).

## Exported policy

`rl/export_policy.py` writes the PPO actor network (103→128→128→6, tanh) as `galaxian-mlp-v1` JSON.
The server runs it with a plain Java forward pass (`MlpPolicy`) and needs no Python or PyTorch at
runtime. It is checked two ways: logits are compared with PyTorch on recorded observations
(`Cli policy-check`, maximum error about 5e-7), and complete episodes driven by PyTorch and by the
Java export must produce identical action sequences (`rl/evaluate.py` parity step).

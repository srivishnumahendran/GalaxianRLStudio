# Docker and deployment

Public deployment is **deferred**. Nothing has been deployed, and no cloud resources were created.
This page describes how to run the app locally or on a Linux host when its owner decides to.

## Image

`Dockerfile` has two stages:

1. `maven:3.9.9-eclipse-temurin-21` builds the engine and server, **running both test suites on
   Linux**, and produces one shaded jar. That jar holds the frontend, the original assets and the
   release data (`policy.json`, `results.json`, `replays.json`).
2. `eclipse-temurin:21-jre-alpine` runs it as user 10001 (non-root). The jar is read-only, and the
   image has a `HEALTHCHECK` on `GET $GRS_BASE_PATH/api/health`. JVM options: Serial GC,
   `MaxRAMPercentage=60`, exit on out-of-memory.

The runtime image contains no Python, PyTorch or training code.

```bash
docker build -t galaxian-rl-studio:0.1.0 --build-arg GRS_BUILD_COMMIT=$(git rev-parse --short HEAD) .
```

## Compose

```bash
cp deploy/example.env .env      # optional; every setting has a default
docker compose up -d --build
open http://127.0.0.1:8093/galaxian/
docker compose ps               # health status
docker compose logs --tail 50
docker compose down
```

`compose.yaml` sets:

* `read_only: true`, with a 16 MB `tmpfs` at `/tmp`. The app writes nothing to disk.
* `cap_drop: [ALL]` and `no-new-privileges`.
* `mem_limit` 384m and `cpus` 1.0 by default (`GRS_MEM_LIMIT`, `GRS_CPUS`), plus `pids_limit` 128.
* Logs: `json-file` with 3 × 10 MB rotation, so at most 30 MB.
* A port bound to `127.0.0.1` by default (`GRS_BIND`, `GRS_HOST_PORT`, default 8093).
* `restart: unless-stopped` and a health check.

Runtime configuration lives entirely in environment variables (`deploy/example.env` and
[ARCHITECTURE.md](ARCHITECTURE.md#limits-and-safety)), outside the image. To serve different release
data without rebuilding, mount a directory containing `policy.json`, `results.json` and `replays.json`
and set `GRS_DATA_DIR` to it.

### Base path

The app is served under `GRS_BASE_PATH` (default `/galaxian`). Every URL in the frontend is
relative, so the same build works under any prefix, or at the root with `GRS_BASE_PATH=/`.
`/galaxian` redirects to `/galaxian/`, and `/` redirects to `/galaxian/`.

### Behind a reverse proxy (shared host)

Route `/galaxian*` to the container without stripping the prefix, and pass WebSocket upgrades through.
Set `GRS_TRUST_PROXY=true` only when the proxy sets `X-Forwarded-For` and `X-Forwarded-Host`; the
per-address limit and origin check then use them. `deploy/proxy-test/` is a working Caddy example and
the setup used for the proxy test:

```bash
docker compose -f compose.yaml -f deploy/proxy-test/compose.yaml up -d --build
open http://127.0.0.1:8094/galaxian/
```

For nginx, the equivalent is a `location /galaxian/` block with `proxy_http_version 1.1`, the
`Upgrade` and `Connection` headers, and `proxy_read_timeout` above 45 s.

## Upgrade and rollback

Images are tagged by version (`GRS_IMAGE_TAG`). The app is stateless, so an upgrade only ends the
games in progress.

```bash
# upgrade
git pull && docker compose build && GRS_IMAGE_TAG=0.1.1 docker compose up -d
# roll back: start the previous tag (keep it: docker image ls galaxian-rl-studio)
GRS_IMAGE_TAG=0.1.0 docker compose up -d
```

Keep the previous image until the new one passes its health check and a manual check of `/galaxian/`.
Remove old tags with `docker image rm galaxian-rl-studio:<old>`, never with a broad prune on a shared
host.

## Checks run

See [RESULTS.md](RESULTS.md#browser-and-container-checks) for the Linux-container checks:
health, redirects, static assets, downloads, WebSocket play/agent/replay through the proxy,
non-root user, read-only file system, and memory and CPU measurements.

## Note on port 8080 on the development Mac

On the development Mac, WebSocket connections to any local server on port 8080 failed with
`1002 Unknown opcode` (a minimal echo server showed the same), while every other port worked. The
cause is something on that machine intercepting port 8080, not the app. Local runs therefore use
port 8093. Inside the container the app still listens on 8080.

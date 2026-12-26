# Tools and services used

## Accounts and paid services

| Item | Used for | Cost |
|---|---|---|
| GitHub account (existing) | Private repository and GitHub Actions CI | Free tier; the private-repo Actions minutes are within the free allowance |
| Docker Hub (anonymous pulls) | Base images | Free, no account used |
| Cloud hosting | **Not used.** Deployment is deferred. | – |
| Paid APIs, LLMs, GPUs, cloud training | **Not used.** Training ran on the local laptop CPU. | – |

No subscriptions were bought and no cloud resources were created.

## Software installed locally (no account needed)

| Tool | Version | Where | Purpose |
|---|---|---|---|
| Temurin JDK | 21.0.13 | `~/.local/tools/jdk-21.0.13.1+2` (user-level) | Build and run the server |
| JDK (pre-existing) | 13.0.1 | `/usr/bin/java` | Original game, engine CLI |
| Apache Maven | 3.9.9 | `~/.local/tools/apache-maven-3.9.9`; the repo uses `./mvnw` | Build |
| Python venv `.venv-train` | Python 3, torch 2.2.2, stable-baselines3 2.3.2, gymnasium 0.29.1, numpy 1.26.4 | repo-local, gitignored | Training and evaluation only |
| GitHub CLI `gh` | 2.107.0 | `~/.local/bin/gh` | Creating the repository and checking CI |
| Docker Desktop (pre-existing) | Engine 29.10.1 | – | Image build, Linux container checks |
| Node.js (pre-existing) | 24.20 | – | Browser tests |
| Playwright | 1.66.1 (with the cached Chromium 1260) | `tests/browser/node_modules` (gitignored) | Desktop and mobile browser journeys |

## Libraries in the shipped app

Javalin 7.3.0 (Jetty 12.1), Jackson 2.20, SLF4J simple 2.0, plus the engine. The frontend uses no
libraries, framework or build step.

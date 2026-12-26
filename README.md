# Galaxian RL Studio

Play a Galaxian-style arcade game in the browser, watch baseline and reinforcement-learning agents
play it, and compare their recorded results honestly.

It is built on the Java/Slick2D game written by **Team 38** for the University of Nottingham's
G52GRP group project. The original game is kept unchanged: see [docs/ORIGINAL_GAME.md](docs/ORIGINAL_GAME.md)
and [docs/ORIGINAL_README.md](docs/ORIGINAL_README.md).

| | |
|---|---|
| **Play** | Keyboard or touch controls, pause, resume and restart, sound (off until you turn it on), a summary card after each run, and your best score kept in your browser. |
| **Watch** | Run a **new episode** with the trained PPO policy, the scripted baseline, random actions or the do-nothing reference, on any seed and at 0.5–8× speed. Or open a **saved replay** of a held-out episode. An optional overlay shows the policy's action probabilities and nearby threats. |
| **Compare** | Held-out results for 200 seeds: score distributions, survival, game events, paired differences, the training curve, and plain definitions of the observation, actions and reward. Limitations are stated plainly. |

![Watch view](docs/evidence/screenshots/desktop-watch-ppo.png)

## Result in one paragraph

On 200 held-out seeds, PPO averaged **8,866** points, against **13,929** for the hand-written scripted
baseline, **2,921** for random actions and **0** for doing nothing. **PPO clearly beats random play
but does not beat the scripted baseline.** It scores higher than the scripted baseline on only 8 of
200 seeds, mostly because it collides with diving enemies. Training ran for 30M steps (the full
budget) on a laptop CPU under a protocol frozen before training, with one documented amendment.
Details: [docs/RESULTS.md](docs/RESULTS.md).

## Run it

```bash
docker compose up -d --build          # http://127.0.0.1:8093/galaxian/
```

Without Docker (JDK 17+; the project is built and tested with JDK 21):

```bash
./mvnw -pl server -am package
GRS_PORT=8093 java -jar server/target/galaxian-server.jar     # http://127.0.0.1:8093/galaxian/
```

## How it works

A single headless Java simulation (`engine/`) runs the game. It is a frame-exact port of the original
rules, checked against the original source by `tools/fidelity/run.sh`. The server (`server/`) runs one
simulation per browser connection and streams frames over a WebSocket. The browser (`web/`, plain
JavaScript) only draws them with the original sprites and sends inputs. Training (`rl/`, Python and
Stable-Baselines3) uses the same Java simulation through a batched pipe. The trained network is
exported to JSON and runs in plain Java, so the web app needs no Python.

## Documentation

| Topic | |
|---|---|
| Architecture and limits | [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) |
| Simulation, rule changes, environment contract | [docs/SIMULATION.md](docs/SIMULATION.md) |
| Evaluation protocol (frozen) and amendment | [evaluation/PROTOCOL.md](evaluation/PROTOCOL.md), [evaluation/AMENDMENTS.md](evaluation/AMENDMENTS.md) |
| Reproducing training and evaluation | [docs/TRAINING_AND_EVALUATION.md](docs/TRAINING_AND_EVALUATION.md) |
| Results, behaviour analysis, limitations | [docs/RESULTS.md](docs/RESULTS.md) |
| Release files and hashes | [release/README.md](release/README.md), [release/MODEL_CARD.md](release/MODEL_CARD.md) |
| Docker, deployment, upgrade and rollback | [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) |
| Resource requirements | [docs/RESOURCE_REQUIREMENTS.md](docs/RESOURCE_REQUIREMENTS.md) |
| Attribution, provenance, open permission questions | [docs/ATTRIBUTION.md](docs/ATTRIBUTION.md) |
| Tools and services used | [docs/TOOLS_AND_SERVICES.md](docs/TOOLS_AND_SERVICES.md) |
| The original desktop game | [docs/ORIGINAL_GAME.md](docs/ORIGINAL_GAME.md) |

## Tests

* `./mvnw verify` runs the engine and server tests: determinism, controls, collisions, scoring, the
  shooting limit, termination, reset isolation, observation validity, policy parity, the session
  protocol and limits.
* `tools/fidelity/run.sh` compares the original game with the port.
* `tests/browser/journeys.mjs` drives desktop and mobile journeys in Chromium against a running server.

CI runs all of these, plus a Linux container smoke test.

## Credits and licence

The original game, art and sound are by Team 38: Sri Mahendran, Mohammed Bait Othman, Kamil Skora,
Louis Tsang, Shuchi Zhang and Xuanhao Zhang. The project uses Slick2D and LWJGL. "Galaxian" is a Namco
arcade game; this is a non-commercial study project with no affiliation. **No licence has been chosen.**
The repository is private. See [docs/ATTRIBUTION.md](docs/ATTRIBUTION.md) for the questions to settle
before any public release.

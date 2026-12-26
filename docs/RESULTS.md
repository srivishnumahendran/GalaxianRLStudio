# Results and limitations

All numbers come from files in this repository. Held-out evaluation: [`release/results.json`](../release/results.json),
per-episode logs in [`release/eval/`](../release/eval/). Training: [`release/training/`](../release/training/). Evidence: [`docs/evidence/`](evidence/).

## Summary

The trained PPO policy **clearly beats random play but does not beat the hand-written scripted
baseline.** On 200 held-out seeds it scores 8,866 on average, against 13,929 for the scripted rules
and 2,921 for random actions. It scores higher than the scripted baseline on 8 seeds and lower on 192.
This is a real, reproducible model result, not a bug. The exported policy reproduces the PyTorch
checkpoint exactly, and every recorded episode re-simulates to the same score.

## Held-out evaluation (seeds 900000–900199, 5-minute episodes, greedy actions)

| Policy | Mean score [95% CI] | Median | p10–p90 | Survived (mean) | Full 5 min | Lives lost | Kills | Accuracy | Levels cleared | Idle |
|---|---|---|---|---|---|---|---|---|---|---|
| **PPO (trained)** | **8,866** [8,498–9,241] | 9,235 | 5,156–12,234 | 240 s | 68/200 | 2.47 | 140.5 | 50% | 2.42 | 0.3% |
| Scripted baseline | 13,929 [13,707–14,149] | 13,935 | 11,837–15,932 | 300 s | 199/200 | 0.36 | 211.0 | 76% | 3.94 | 29% |
| Random baseline | 2,921 [2,758–3,096] | 2,540 | 1,769–4,713 | 186 s | 44/200 | 2.62 | 50.4 | 28% | 0.39 | 17% |
| Do-nothing reference | 0 | 0 | 0–0 | 300 s | 200/200 | 0.00 | 0 | – | 0 | 100% |

Paired per-seed score differences, with bootstrap 95% CIs (10,000 resamples):

| Comparison | Mean difference [95% CI] | Median | PPO higher / tie / lower |
|---|---|---|---|
| PPO − scripted | −5,063 [−5,498, −4,620] | −4,785 | 8 / 0 / 192 |
| PPO − random | +5,945 [+5,533, +6,355] | +5,940 | 195 / 0 / 5 |
| PPO − do-nothing | +8,866 [+8,492, +9,240] | +9,235 | 200 / 0 / 0 |

## Training

* **Configuration:** the frozen protocol's single configuration. PPO (Stable-Baselines3 2.3.2), separate
  2×128 tanh actor and critic networks, 16 environments, structured 103-value observation, 6 actions,
  frame skip 4. Reward: 0.01 × score − 2 × lives lost.
* **Run:** 30.0M agent steps, the full step budget, in two sessions: 4.94M steps in about 61 minutes of
  real compute, then 25.06M steps in 54.5 minutes. Laptop CPU only (i9-8950HK); no GPU and no cloud.
* **Amendment 1, the only deviation:** the 3-hour cap was first measured with a wall clock that
  kept running while the Mac slept for 2 h 46 min. That stopped session 1 at 4.94M steps. The cap
  now counts awake time, and the run resumed from the last checkpoint. See
  [`evaluation/AMENDMENTS.md`](../evaluation/AMENDMENTS.md). The same change fixed a bookkeeping crash
  after the stop; it did not affect the model.
* **Validation curve:** 62 checkpoints on 20 validation seeds. Validation scores climb from about 2,800
  (random level) to 6,000–9,800 by 3M steps, then fluctuate without a clear upward trend.
* **Selected checkpoint:** step 13,000,000, the highest mean validation score (9,846) under the
  frozen rule. Taking the maximum over 62 noisy 20-seed estimates is optimistic. The held-out mean of
  8,866 is the unbiased figure.
* **Adjustment:** none beyond amendment 1. The protocol allowed one evidence-based hyperparameter
  adjustment, and it was not used. The remaining gap is a behaviour problem (see below), so a further
  run would need reward or observation changes that the frozen protocol does not cover.

## Behaviour inspection

* **No inactivity exploit.** In the original rules, a ship that stays at the spawn point is almost never
  hit (do-nothing reference: 300 s survival, 0 points). PPO does not use this: it moves 99.7% of the
  time and picks NOOP in under 1% of decisions. The reward has no survival term, so standing still
  earns nothing.
* **Fire spamming.** PPO chooses an action that includes FIRE in 89% of decisions. That is legitimate:
  the game itself allows only one shot on screen, so extra presses cost nothing. Its accuracy (50%)
  is lower than the scripted baseline's (76%).
* **Why it loses to the scripted baseline:** collisions with diving enemies (1.49 deaths per episode,
  against 0.01 for scripted). The scripted rules extrapolate divers' paths and step aside; PPO has not
  learned to do this reliably. 132 of 200 PPO episodes end before 5 minutes.
* **Weakest episodes:** two held-out episodes scored under 3,000 (2,410 and 2,960), with the ship
  moving the whole time. The longest NOOP streak in any episode is 27 decisions (1.8 s).
* **Invalid inputs:** none possible. Observations are finite and clipped (a test checks this), actions
  are validated at the protocol boundary, and the Java and Python sides agree on every step
  (`EnvServer` round-trip test and 12/12 replay checks).

## Consistency checks

| Check | Result |
|---|---|
| Original game vs headless port, frame by frame (36 episodes, 596,903 frames) | 0 mismatches ([`evidence/fidelity.txt`](evidence/fidelity.txt)) |
| Exported Java policy vs PyTorch logits (427 recorded observations) | max error 4.8e-7, 0 argmax disagreements |
| Full episodes, PyTorch-driven vs Java export (20 development seeds) | 20/20 identical action sequences |
| Recorded held-out episodes re-simulated from seed + actions (800 episodes) | 800/800 identical |
| Browser (live server) vs batch evaluator, same PPO seed | identical score (seed 900000: 4,100) |
| Saved replays in the browser | recorded score reproduced ✓ |

The browser and the batch evaluator run the same Java classes. The browser check confirms that the
live server, which steps frames at 60 Hz with a frame-level driver, matches the batch runner.

## Browser and container checks

Real Chromium (Playwright 1.66.1, Chromium 1260) at desktop size (1280×900) and in Pixel 7 emulation
with touch input:

* **Direct to the server jar:** 18/18 checks passed, including the busy state with
  `GRS_MAX_AGENT_RUNS=1`. [`evidence/browser_journeys_local.txt`](evidence/browser_journeys_local.txt)
* **Linux container behind a Caddy reverse proxy at `/galaxian/`:** 17/17 checks passed.
  [`evidence/browser_journeys_proxy_container.txt`](evidence/browser_journeys_proxy_container.txt)

The checks cover:

* Play: keyboard play; pause, resume and restart; sound off by default, then on and off.
* Watch: a new episode for each policy, with correct trained/not-trained labels; a complete PPO
  episode matching the recorded held-out score; a saved replay with pause and speed changes,
  reproducing its recorded score.
* Compare: the view renders 4 policies and 800 episode points.
* Robustness: invalid seeds rejected; no page errors; closing the page frees the server session.
* Mobile: touch movement and a single-tap shot; Watch and Compare usable, with no horizontal overflow.
* HTTP: prefix redirect (301), static assets, downloads, API, CSP header, and encoded path traversal
  (the app returns 404).

These are browser journeys driven by automation. A person did not play through them by hand. The
first HTTP check is an API-level check, not a browser walkthrough.

**Restart recovery** was checked with a browser connected to the container during
`docker compose restart`. The page says the game ended because sessions are temporary, reconnects
by itself (13 s here) and starts a new game with no page errors. Screenshot:
[`evidence/screenshots/restart-recovery.png`](evidence/screenshots/restart-recovery.png).

**Linux container:** the image build runs the engine and server test suites on Linux (Debian-based
Maven image). The runtime image runs as uid 10001 on a read-only root file system with all
capabilities dropped. Health is reported as `healthy`, and `/galaxian` returns 301 to `/galaxian/`.
WebSockets work through a mapped host port and through the proxy.

**Bugs found by these checks and fixed:**

* A FIRE tap shorter than one frame was lost. The server now holds the press until the next tick.
* Restart showed no confirmation.
* Two simultaneous agent-run requests could deadlock the server. The agent-slot reservation is now
  lock-free.
* `GRS_BASE_PATH=/../x` was accepted.
* The per-address limit trusted the client-controlled first `X-Forwarded-For` entry.

## Limitations

* **One configuration and one training seed.** Run-to-run variance is unknown. The CIs cover
  episode-to-episode variation only.
* **A strong scripted baseline.** It was hand-written using development seeds and the same
  observation. Losing to it is the main negative result.
* **A 5-minute episode cap** bounds every score. The scripted baseline survives almost every episode,
  so its score is capped more than PPO's.
* **Structured state, not pixels.** No computer vision is involved.
* **Agents decide every 4 frames.** Humans play every frame.
* **Not the original renderer.** The browser draws the simulation's state with the original sprites;
  it is not the Slick2D renderer. The port matches the original rules frame by frame, apart from the
  three documented changes around game over ([SIMULATION.md](SIMULATION.md)).
* **Contended resource figures.** They were measured on Mac Docker while another project's containers
  were running. See [RESOURCE_REQUIREMENTS.md](RESOURCE_REQUIREMENTS.md).

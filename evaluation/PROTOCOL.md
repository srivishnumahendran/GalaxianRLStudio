# Evaluation protocol (frozen before training)

The machine-readable protocol is [`protocol.json`](protocol.json). It was committed before the
main training run started, and later changes are visible in git history.

| Item | Frozen value |
|---|---|
| Observation | 103 structured state features, v1 ([`Observation.java`](../engine/src/main/java/galaxian/sim/Observation.java)). Not pixels. |
| Actions | 6 discrete: NOOP, LEFT, RIGHT, FIRE, LEFT+FIRE, RIGHT+FIRE. Each is held for 4 frames (15 decisions/s). |
| Reward (training only) | 0.01 × score gained − 2.0 × lives lost. No survival bonus. |
| Termination | The last of 3 lives is lost. Truncated after 18,000 frames (5 min of game time). |
| Training seeds | Sequential from 10,000,000, one per episode. |
| Validation seeds | 500000–500019. Used only for checkpoint selection. |
| Held-out seeds | 900000–900199. Used only for the final comparison. |
| Development seeds | 0–99999. Used for tests, the fidelity harness and scripted-baseline design. |
| Budget | 30M agent steps, or 3 h wall clock, whichever comes first. 16 envs. One configuration; at most one evidence-based adjustment. |
| Checkpoint rule | Every 500k steps. Pick the best mean validation game score (greedy actions); ties go to fewer lives lost, then the earlier checkpoint. |
| Metrics | Game score (primary); frames survived; lives lost; deaths by cause; kills by type; diving kills; shots; accuracy; levels cleared; idle fraction. |
| Policies | random (seeded uniform); scripted (rules on the same observation); PPO (greedy); do-nothing (reference only). |

Known exploit, found before training: a ship that never leaves the spawn point is almost never hit
on level 1. This is a property of the original rules, and the fidelity harness confirms it. Survival
alone is therefore not success. The reward gives nothing for it, and the comparison always reports
the do-nothing reference and the idle fraction next to survival.

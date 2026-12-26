# Model card: Galaxian RL Studio PPO policy v0.1.0

* **Task:** play the Team 38 Galaxian remake (headless Java port) to maximise game score within
  5-minute episodes.
* **Algorithm:** PPO (Stable-Baselines3 2.3.2, PyTorch 2.2.2, CPU), the single configuration in the
  frozen protocol (`evaluation/protocol.json`).
* **Network:** actor MLP with layers 103 → 128 → 128 → 6, tanh. A critic of the same shape was used
  in training but is not exported. About 31k actor parameters.
* **Input:** a 103-value structured state vector, version 1: ship, shot, lives, convoy columns, 6
  nearest attackers, 6 nearest enemy bullets. **Not pixels.**
* **Output:** one of NOOP, LEFT, RIGHT, FIRE, LEFT+FIRE, RIGHT+FIRE. Each is held for 4 frames, and the
  greedy (argmax) action is taken.
* **Training:** 30.0M agent steps on training seeds 10,000,000 and up, with reward
  0.01 × score − 2 × lives lost.
* **Selection:** checkpoint step 13,000,000, by mean score on 20 validation seeds (9,846).
* **Held-out result:** 200 seeds, mean score 8,866 (95% CI 8,498–9,241), median 9,235.
  * Beats random play: +5,945 per seed, higher on 195/200 seeds.
  * **Loses to the hand-written scripted baseline:** −5,063 per seed, higher on only 8/200 seeds.
* **Known behaviour:**
  * Moves almost all the time (idle 0.3%) and fires at every opportunity.
  * Most deaths come from colliding with diving enemies (1.5 per episode).
  * Does not use the original game's spawn-idling property.
* **Intended use:** demonstration and comparison in Galaxian RL Studio. It is not a general game-playing
  agent and has not been tested outside this simulation, its observation version or 4-frame decisions.
* **Files:** `policy.json` (runtime, SHA-256 `0c6948dc…`) and `ppo_checkpoint.zip` (SB3, `36b96848…`).
* **Licence:** none chosen. See `docs/ATTRIBUTION.md`, which covers the inherited game and assets.

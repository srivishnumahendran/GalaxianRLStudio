# Training and evaluation: how to reproduce

The protocol was frozen and committed before the main training run: [`evaluation/protocol.json`](../evaluation/protocol.json),
summarised in [`evaluation/PROTOCOL.md`](../evaluation/PROTOCOL.md). Every deviation from it is recorded in
[`evaluation/AMENDMENTS.md`](../evaluation/AMENDMENTS.md); there is exactly one. Results are in [RESULTS.md](RESULTS.md).

## Setup

```bash
./mvnw -q -pl engine package -DskipTests          # engine/target/galaxian-engine.jar (JDK 11+)
python3 -m venv .venv-train
.venv-train/bin/pip install -r rl/requirements-train.txt
```

The training dependencies (PyTorch, Stable-Baselines3, Gymnasium) are used only here. The web app and
its Docker image never load them.

## 1. Adapter checks

```bash
java -jar engine/target/galaxian-engine.jar bench                  # raw simulation speed
./mvnw -q -pl engine test                                          # includes the EnvServer protocol round trip
.venv-train/bin/python rl/train.py --run runs/smoke --timesteps 50000 --eval-interval 25000
```

Measured on the development laptop (i9-8950HK, 6 cores / 12 threads, macOS):

* Raw simulation: about 711k frames/s on one thread.
* Batched Python adapter: 60k agent steps/s with 8 environments and 83k with 16, under random actions.
* PPO training: about 3–5k agent steps/s with 16 environments, limited by the PyTorch updates.
* Python-driven episodes re-simulated by `Cli replay-check`: 12/12 identical.

## 2. Main run

```bash
.venv-train/bin/python rl/train.py --run runs/ppo_v1                      # session 1
.venv-train/bin/python rl/train.py --run runs/ppo_v1 --hours 1.95        # session 2 (amendment 1)
```

* Configuration: PPO (Stable-Baselines3), with separate 2×128 tanh actor and critic networks, 16
  environments × 512 steps, batch 2048, 4 epochs, learning rate 3e-4, γ 0.99, λ 0.95, clip 0.2,
  entropy 0.01, seed 1. All values come from the frozen protocol.
* Training seeds: sequential from 10,000,000, one new seed per episode. After a resume, training
  continues from the next unused seed.
* Checkpoints: every 500k steps, in `runs/ppo_v1/checkpoints/step_N.zip`. A run resumes from the latest one.
* Validation: 20 seeds (500000–500019), greedy actions, appended to `validation.jsonl`.
* Selection: the highest mean validation score; ties go to fewer lives lost, then the earlier
  checkpoint (`selected.json`).
* Budget: 30M steps or 3 h of awake wall-clock time, whichever comes first (amendment 1).

## 3. Release and held-out evaluation

```bash
tools/make_release.sh runs/ppo_v1
```

This script:

1. Copies the selected checkpoint to `release/ppo_checkpoint.zip`.
2. Exports the actor to `release/policy.json` (`rl/export_policy.py`), with about 500 PyTorch test vectors.
3. Checks the Java forward pass against them (`Cli policy-check`).
4. Runs `rl/evaluate.py`, which:
   * plays 20 development-seed episodes driven by PyTorch and by the Java export, and requires
     identical action sequences;
   * evaluates `ppo`, `scripted`, `random` and `noop` on held-out seeds 900000–900199, recording
     per-episode JSONL with every action in `release/eval/heldout_*.jsonl`;
   * re-simulates every recorded episode (`Cli replay-check`);
   * writes `release/results.json` (distributions, bootstrap 95% CIs, paired differences, training
     curve) and `release/replays.json` (six recorded held-out episodes for the browser).
5. Writes `release/SHA256SUMS`.

Evaluation is deterministic: rerunning it gives identical per-episode results and actions. Only the `wall_ms` timing field, the dates and
the commit field in `results.json` change.

## From a clean checkout, without training

```bash
git clone <repo> && cd GalaxianRLStudio
./mvnw -q -pl engine package -DskipTests
(cd release && shasum -a 256 -c SHA256SUMS)
java -jar engine/target/galaxian-engine.jar policy-check --model release/policy.json --vectors release/policy_test_vectors.jsonl
java -jar engine/target/galaxian-engine.jar evaluate --policy ppo --model release/policy.json \
     --seed-start 900000 --count 200 --out /tmp/ppo.jsonl          # reproduces release/eval/heldout_ppo.jsonl
```

The PyTorch checkpoint `release/ppo_checkpoint.zip` is only needed for the PyTorch parity check or
for further training. Loading it requires `torch` and `stable-baselines3`. Load it only if you trust
the file: SB3 checkpoints contain pickled objects. Verify its hash first.

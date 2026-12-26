# Release artefacts (v0.1.0)

Every file in this directory except this README and `MODEL_CARD.md` is listed with its SHA-256 in
[`SHA256SUMS`](SHA256SUMS). To verify them: `cd release && shasum -a 256 -c SHA256SUMS`.

| File | What it is |
|---|---|
| `policy.json` | The trained PPO actor exported for the Java runtime (`galaxian-mlp-v1`, 103→128→128→6, tanh, greedy). The web app loads this file. |
| `ppo_checkpoint.zip` | The selected Stable-Baselines3 checkpoint (step 13,000,000, SHA-256 `36b96848…`). Needed only for PyTorch parity checks or further training. It contains pickled objects, so load it only after verifying its hash. |
| `policy_test_vectors.jsonl` | 427 observations from development-seed episodes, with PyTorch logits (`Cli policy-check`). |
| `results.json` | Held-out evaluation summary shown in the Compare view: distributions, bootstrap CIs, paired differences, training curve, definitions. |
| `replays.json` | Six recorded held-out episodes (seed + action string) for the saved-replay player. The server verifies them by re-simulation. |
| `eval/heldout_{ppo,scripted,random,noop}.jsonl` | One line per held-out episode (seeds 900000–900199): all metrics plus the full action string. |
| `eval/parity*.json*` | PyTorch vs Java-export episode parity (20 development seeds). |
| `training/` | `validation.jsonl` (62 checkpoints), `selected.json` (frozen-rule selection), `selected_session1.json` (selection before amendment 1), `config.json` (exact configuration and library versions), `train_episodes.csv.gz` (metrics of every training episode). |

Produced by `tools/make_release.sh runs/ppo_v1` at commit `794101f`. See
[`docs/TRAINING_AND_EVALUATION.md`](../docs/TRAINING_AND_EVALUATION.md) to reproduce the files and
[`docs/RESULTS.md`](../docs/RESULTS.md) for the interpretation.

The game assets the app needs (`resources/images`, `resources/audio`) are tracked in the repository
itself; they are the original Team 38 files. Their provenance is in
[`docs/ATTRIBUTION.md`](../docs/ATTRIBUTION.md).

# Protocol amendments

`protocol.json` is frozen and has not been edited. This file records every deviation from it, in
order. The protocol allows one evidence-based adjustment.

## Amendment 1: measure the wall-clock cap as awake time (2026-12-26)

**Evidence.** Session 1 of `runs/ppo_v1` started at 2026-12-22 16:09 local time. It ran at about
3–5k agent steps/s up to step 4.5M at 17:08. The Mac then went into system sleep (lid closed). The
`pmset -g log` power log shows only maintenance DarkWakes from about 17:10 to 19:56. `train.py`
measured its limit with `time.time()`, which keeps advancing while the system sleeps. At the first
wake (19:56:29) the 3 h deadline had passed, and the run stopped at 4,940,912 steps. Throughput over
the sleep interval works out at 44 steps/s. About 61 minutes of the 3 h was real compute.

**Classification.** This is an infrastructure bug, not a model result. There is a separate
bookkeeping bug: after stopping, the script validated a second time against a closed CSV file and
exited before writing `selected.json`. Both are fixed in `rl/train.py`. No model or checkpoint was
affected.

**Change.** The cap is now measured with `time.monotonic()`, which does not advance during macOS
sleep. The run resumes from `checkpoints/step_4940912.zip`. It continues training seeds in sequence
and gets the remaining awake budget of **1.95 h** (`--hours 1.95`), which is 3 h minus the ~61 min
already used, rounded down. The 30M-step budget still applies.

**Unchanged.** Hyperparameters, observation, actions, reward, termination, seeds, validation interval,
selection rule and evaluation metrics. Held-out seeds stay unused until the final evaluation.

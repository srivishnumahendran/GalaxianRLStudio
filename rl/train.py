#!/usr/bin/env python3
"""Train the PPO policy under the frozen protocol (evaluation/protocol.json).

    python rl/train.py --run runs/ppo_v1                 # main run (resumes if interrupted)
    python rl/train.py --run runs/smoke --timesteps 50000 --eval-interval 25000   # smoke test

Writes into the run directory:
  config.json             exact configuration used (protocol + overrides + versions)
  checkpoints/step_N.zip  SB3 checkpoints at every validation point (resume source)
  validation.jsonl        validation results per checkpoint (validation seeds only)
  train_episodes.csv      game metrics of every finished training episode
  selected.json           checkpoint chosen by the frozen selection rule
Held-out evaluation seeds are never touched here.
"""
from __future__ import annotations

import argparse
import csv
import json
import platform
import sys
import time
from pathlib import Path

import numpy as np
import torch
from stable_baselines3 import PPO
from stable_baselines3.common.callbacks import BaseCallback

sys.path.insert(0, str(Path(__file__).resolve().parent))
from galaxian_rl.javaenv import GalaxianVecEnv, SeedSchedule, run_episodes  # noqa: E402
from galaxian_rl.paths import PROTOCOL, ROOT  # noqa: E402


def load_protocol() -> dict:
    return json.loads(PROTOCOL.read_text())


def selection_key(row: dict):
    """Frozen rule: highest mean validation score; ties -> fewer mean lives lost -> earlier step."""
    return (row["mean_score"], -row["mean_lives_lost"], -row["timesteps"])


class ValidationCallback(BaseCallback):
    def __init__(self, run: Path, proto: dict, interval: int, deadline: float):
        super().__init__()
        self.run = run
        self.proto = proto
        self.interval = interval
        self.deadline = deadline
        env = proto["environment"]
        self.frame_skip = env["frame_skip"]
        self.max_frames = env["max_frames"]
        v = proto["seeds"]["validation"]
        self.val_seeds = list(range(v["start"], v["start"] + v["count"]))
        self.next_eval = None
        self.csv_path = run / "train_episodes.csv"
        self.csv_file = None
        self.writer = None

    def _on_training_start(self) -> None:
        new = not self.csv_path.exists()
        self.csv_file = open(self.csv_path, "a", newline="")
        self.writer = csv.writer(self.csv_file)
        if new:
            self.writer.writerow(["timesteps", "seed", "score", "frames", "lives_lost", "kills", "shots_fired",
                                  "shaped_return", "terminated"])
        self.next_eval = (self.num_timesteps // self.interval + 1) * self.interval

    def _on_step(self) -> bool:
        for info in self.locals["infos"]:
            g = info.get("game")
            if g:
                self.writer.writerow([self.num_timesteps, g["seed"], int(g["score"]), int(g["frames"]),
                                      int(g["lives_lost"]), int(g["kills"]), int(g["shots_fired"]),
                                      round(info["episode"]["r"], 3), int(not info["TimeLimit.truncated"])])
        if self.num_timesteps >= self.next_eval:
            self.next_eval += self.interval
            self.validate()
        if time.monotonic() > self.deadline:
            print("wall-clock limit reached; stopping (checkpoint saved)", flush=True)
            self.validate()
            return False
        return True

    def validate(self) -> None:
        step = self.num_timesteps
        ckpt = self.run / "checkpoints" / f"step_{step}.zip"
        self.model.save(ckpt)
        if self.csv_file and not self.csv_file.closed:
            self.csv_file.flush()
        policy = self.model.policy

        def act(obs):
            with torch.no_grad():
                a, _ = policy.predict(obs, deterministic=True)
            return a

        t0 = time.time()
        res = run_episodes(act, self.val_seeds, self.frame_skip, self.max_frames, num_envs=10)
        scores = [r["score"] for r in res]
        row = {
            "timesteps": step,
            "checkpoint": str(ckpt.relative_to(self.run)),
            "mean_score": float(np.mean(scores)),
            "median_score": float(np.median(scores)),
            "mean_frames": float(np.mean([r["frames"] for r in res])),
            "mean_lives_lost": float(np.mean([r["lives_lost"] for r in res])),
            "mean_kills": float(np.mean([r["kills"] for r in res])),
            "idle_fraction": float(np.mean([r["frames_idle"] / max(1, r["frames_alive"]) for r in res])),
            "action_hist": np.bincount(np.array([int(c) for r in res for c in r["actions"]]), minlength=6).tolist(),
            "wall_time": time.time(),
            "validation_seconds": round(time.time() - t0, 2),
        }
        with open(self.run / "validation.jsonl", "a") as f:
            f.write(json.dumps(row) + "\n")
        print(f"[validate] step={step} mean_score={row['mean_score']:.0f} median={row['median_score']:.0f} "
              f"lives_lost={row['mean_lives_lost']:.2f} idle={row['idle_fraction']:.2f} "
              f"actions={row['action_hist']} ({row['validation_seconds']}s)", flush=True)

    def _on_training_end(self) -> None:
        if self.csv_file:
            self.csv_file.close()


def latest_checkpoint(run: Path):
    ckpts = sorted((run / "checkpoints").glob("step_*.zip"), key=lambda p: int(p.stem.split("_")[1]))
    return ckpts[-1] if ckpts else None


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--run", required=True, type=Path)
    ap.add_argument("--timesteps", type=int, help="override the protocol budget (smoke tests only)")
    ap.add_argument("--eval-interval", type=int, help="override the validation interval (smoke tests only)")
    ap.add_argument("--hours", type=float, help="override the wall-clock limit")
    ap.add_argument("--threads", type=int, default=4, help="torch CPU threads")
    ap.add_argument("--select-only", action="store_true",
                    help="apply the frozen selection rule to validation.jsonl and write selected.json; no training")
    args = ap.parse_args()

    proto = load_protocol()
    tr = proto["training"]
    env_cfg = proto["environment"]
    budget = args.timesteps or tr["budget_timesteps"]
    interval = args.eval_interval or proto["checkpoint_selection"]["interval_timesteps"]
    hours = args.hours or tr["wall_clock_limit_hours"]
    run: Path = args.run if args.run.is_absolute() else ROOT / args.run
    (run / "checkpoints").mkdir(parents=True, exist_ok=True)
    torch.set_num_threads(args.threads)

    config = {
        "protocol": proto,
        "overrides": {"timesteps": args.timesteps, "eval_interval": args.eval_interval, "hours": args.hours},
        "effective": {"budget_timesteps": budget, "interval_timesteps": interval, "wall_clock_limit_hours": hours},
        "versions": {"python": platform.python_version(), "torch": torch.__version__,
                     "stable_baselines3": __import__("stable_baselines3").__version__, "numpy": np.__version__,
                     "platform": platform.platform(), "machine": platform.machine()},
    }
    cfg_path = run / "config.json"
    if not cfg_path.exists():
        cfg_path.write_text(json.dumps(config, indent=2))

    if args.select_only:
        write_selection(run, proto, None, None, None)
        return

    hp = tr["hyperparameters"]
    # Training seeds: sequential from the protocol base. On resume, continue after the last used seed
    # (recorded in the episode log) so no training episode repeats.
    base = proto["seeds"]["training"]["base"]
    log = run / "train_episodes.csv"
    if log.exists():
        with open(log) as f:
            seeds_used = [int(r["seed"]) for r in csv.DictReader(f)]
        if seeds_used:
            base = max(seeds_used) + 1 + tr["n_envs"]
    env = GalaxianVecEnv(tr["n_envs"], env_cfg["frame_skip"], env_cfg["max_frames"], SeedSchedule(base))

    resume = latest_checkpoint(run)
    if resume:
        print(f"resuming from {resume}", flush=True)
        model = PPO.load(resume, env=env, device="cpu")
    else:
        model = PPO(
            "MlpPolicy", env, device="cpu", seed=tr["seed"], verbose=0,
            n_steps=hp["n_steps"], batch_size=hp["batch_size"], n_epochs=hp["n_epochs"],
            learning_rate=hp["learning_rate"], gamma=hp["gamma"], gae_lambda=hp["gae_lambda"],
            clip_range=hp["clip_range"], ent_coef=hp["ent_coef"], vf_coef=hp["vf_coef"],
            max_grad_norm=hp["max_grad_norm"],
            policy_kwargs={"net_arch": {"pi": hp["net_arch"], "vf": hp["net_arch"]}, "activation_fn": torch.nn.Tanh},
        )
    remaining = budget - model.num_timesteps
    # Amendment 1 (evaluation/AMENDMENTS.md): the limit is awake time. time.monotonic() does not advance
    # while macOS sleeps, unlike time.time(), which let a 2h46m system sleep consume the first session.
    deadline = time.monotonic() + hours * 3600
    cb = ValidationCallback(run, proto, interval, deadline)
    t0 = time.time()
    start_steps = model.num_timesteps
    if remaining > 0:
        model.learn(total_timesteps=remaining, callback=cb, reset_num_timesteps=False, progress_bar=False)
    elapsed = time.time() - t0
    # The callback validates at every interval and when it stops on the time limit; only validate here
    # if the final step has no checkpoint yet (e.g. the budget ended between intervals).
    if not (run / "checkpoints" / f"step_{model.num_timesteps}.zip").exists():
        cb.csv_file = None
        cb.validate()
    env.close()
    write_selection(run, proto, model.num_timesteps, start_steps, elapsed)


def write_selection(run: Path, proto: dict, final_steps, start_steps, elapsed) -> None:
    rows = [json.loads(l) for l in open(run / "validation.jsonl")]
    best = max(rows, key=selection_key)
    sel = {"rule": proto["checkpoint_selection"]["rule"], "selected": best, "candidates": len(rows),
           "final_timesteps": final_steps if final_steps is not None else max(r["timesteps"] for r in rows)}
    if elapsed is not None:
        sel["throughput_agent_steps_per_s"] = round((final_steps - start_steps) / max(elapsed, 1e-9), 1)
        sel["session_seconds"] = round(elapsed, 1)
    (run / "selected.json").write_text(json.dumps(sel, indent=2))
    print(json.dumps({k: v for k, v in sel.items() if k != "selected"}))
    print(f"selected {best['checkpoint']} (mean validation score {best['mean_score']:.0f})")


if __name__ == "__main__":
    main()

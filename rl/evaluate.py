#!/usr/bin/env python3
"""Final evaluation under the frozen protocol: every policy on the held-out seeds, in the Java engine.

    python rl/evaluate.py --model release/policy.json --run runs/ppo_v1 --out release

Steps:
  1. parity   PPO episodes driven from PyTorch (SB3 checkpoint, via the Python adapter) and from the
              exported Java policy (Cli evaluate) on development seeds must produce identical actions.
  2. heldout  random, scripted, ppo and noop on seeds 900000-900199 (Cli evaluate, per-episode JSONL).
  3. verify   each recorded episode is re-simulated from its seed and action string (Cli replay-check).
  4. summary  results.json: distributions, bootstrap CIs, paired differences, training curve, definitions.
  5. replays  replays.json: a few recorded held-out episodes for the browser's saved-replay player.
Only the held-out evaluation touches seeds 900000-900199, and nothing here feeds back into training.
"""
from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import json
import subprocess
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
from galaxian_rl.paths import ENGINE_JAR, PROTOCOL, ROOT  # noqa: E402

POLICIES = ["ppo", "scripted", "random", "noop"]
LABELS = {"ppo": "PPO (trained)", "scripted": "Scripted baseline", "random": "Random baseline",
          "noop": "Do-nothing reference"}
BOOT = 10_000


def java(*args: str) -> None:
    subprocess.run(["java", "-jar", str(ENGINE_JAR), *args], check=True)


def load_jsonl(p: Path) -> list:
    return [json.loads(l) for l in p.read_text().splitlines() if l.strip()]


def boot_ci(x: np.ndarray, rng: np.random.Generator) -> list:
    idx = rng.integers(0, len(x), size=(BOOT, len(x)))
    means = x[idx].mean(axis=1)
    return [float(np.percentile(means, 2.5)), float(np.percentile(means, 97.5))]


def parity(model_json: Path, checkpoint: Path, seeds: list, frame_skip: int, max_frames: int, work: Path) -> dict:
    import torch
    from stable_baselines3 import PPO
    from galaxian_rl.javaenv import run_episodes

    model = PPO.load(checkpoint, device="cpu")

    def act(obs):
        with torch.no_grad():
            a, _ = model.policy.predict(obs, deterministic=True)
        return a

    py = run_episodes(act, seeds, frame_skip, max_frames, num_envs=min(8, len(seeds)))
    out = work / "parity_java.jsonl"
    java("evaluate", "--policy", "ppo", "--model", str(model_json), "--seed-start", str(seeds[0]),
         "--count", str(len(seeds)), "--frame-skip", str(frame_skip), "--max-frames", str(max_frames),
         "--out", str(out))
    jv = {r["seed"]: r for r in load_jsonl(out)}
    rows, same = [], 0
    for r in py:
        j = jv[r["seed"]]
        acts = "".join(str(int(a)) for a in r["actions"])
        ok = acts == j["actions"] and int(r["score"]) == j["score"] and int(r["frames"]) == j["frames"]
        same += ok
        rows.append({"seed": r["seed"], "pytorch_score": int(r["score"]), "java_score": j["score"],
                     "identical_actions": acts == j["actions"], "decisions": len(acts)})
    return {"seeds": f"{seeds[0]}-{seeds[-1]} (development)", "episodes": len(rows), "identical": same, "rows": rows}


def summarise(eps: list, rng: np.random.Generator) -> dict:
    s = np.array([e["score"] for e in eps], dtype=float)
    f = np.array([e["frames"] for e in eps], dtype=float)
    q = lambda a, p: float(np.percentile(a, p))  # noqa: E731
    shots = sum(e["shots_fired"] for e in eps)
    hits = sum(e["shots_hit"] for e in eps)
    mean = lambda k: float(np.mean([e[k] for e in eps]))  # noqa: E731
    return {
        "episodes": len(eps),
        "score": {"mean": float(s.mean()), "ci95": boot_ci(s, rng), "median": q(s, 50), "p10": q(s, 10),
                  "p25": q(s, 25), "p75": q(s, 75), "p90": q(s, 90), "min": float(s.min()), "max": float(s.max()),
                  "std": float(s.std(ddof=1))},
        "survival": {"mean_seconds": float(f.mean() / 60), "ci95_seconds": [c / 60 for c in boot_ci(f, rng)],
                     "median_seconds": q(f, 50) / 60,
                     "survived_full_episode": int(sum(1 for e in eps if not e["terminated"])),
                     "mean_lives_lost": mean("lives_lost")},
        "events": {"kills": mean("kills"), "kills_blue": mean("kills_blue"), "kills_purple": mean("kills_purple"),
                   "kills_red": mean("kills_red"), "kills_flagship": mean("kills_flagship"),
                   "diving_kills": mean("diving_kills"), "flagship_bonus_points": mean("flagship_bonus_points"),
                   "shots_fired": mean("shots_fired"), "accuracy_pooled": hits / shots if shots else None,
                   "levels_cleared": mean("levels_cleared"), "max_level_reached": int(max(e["level_reached"] for e in eps)),
                   "deaths_by_bullet": mean("deaths_by_bullet"), "deaths_by_collision": mean("deaths_by_collision"),
                   "idle_fraction": mean("idle_fraction")},
        "actions_histogram": np.bincount(np.array([int(c) for e in eps for c in e["actions"]]), minlength=6).tolist(),
        "per_episode": {"seed": [e["seed"] for e in eps], "score": [e["score"] for e in eps],
                        "seconds": [round(e["frames"] / 60, 2) for e in eps], "lives_lost": [e["lives_lost"] for e in eps]},
    }


def paired(a: list, b: list, rng: np.random.Generator) -> dict:
    sa = {e["seed"]: e["score"] for e in a}
    sb = {e["seed"]: e["score"] for e in b}
    d = np.array([sa[k] - sb[k] for k in sorted(sa)], dtype=float)
    return {"mean_difference": float(d.mean()), "ci95": boot_ci(d, rng), "median_difference": float(np.median(d)),
            "wins": int((d > 0).sum()), "ties": int((d == 0).sum()), "losses": int((d < 0).sum())}


def pick_replays(by_policy: dict, frame_skip: int, max_frames: int, today: str) -> list:
    out = []

    def add(pol: str, e: dict, tag: str, label: str):
        out.append({"id": f"{pol}-{tag}-{e['seed']}", "policy": pol, "label": label, "seed": e["seed"],
                    "actions": e["actions"], "frame_skip": frame_skip, "max_frames": max_frames,
                    "score": e["score"], "frames": e["frames"], "recorded": today,
                    "source": "held-out evaluation episode (re-simulated from seed + recorded actions)"})

    for pol in POLICIES:
        eps = by_policy[pol]
        med = float(np.median([e["score"] for e in eps]))
        e = min(eps, key=lambda x: (abs(x["score"] - med), x["seed"]))
        add(pol, e, "median", f"{LABELS[pol]}: median held-out episode")
    ppo = by_policy["ppo"]
    add("ppo", max(ppo, key=lambda x: (x["score"], -x["seed"])), "best", "PPO (trained): best held-out episode")
    add("ppo", min(ppo, key=lambda x: (x["score"], x["seed"])), "worst", "PPO (trained): worst held-out episode")
    return out


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", required=True, type=Path, help="exported policy (release/policy.json)")
    ap.add_argument("--run", required=True, type=Path, help="training run directory (validation curve, selection)")
    ap.add_argument("--out", required=True, type=Path)
    ap.add_argument("--parity-seeds", type=int, default=20)
    ap.add_argument("--skip-parity", action="store_true")
    args = ap.parse_args()

    proto = json.loads(PROTOCOL.read_text())
    env = proto["environment"]
    fs, mf = env["frame_skip"], env["max_frames"]
    h = proto["seeds"]["held_out_evaluation"]
    seed0, count = h["start"], h["count"]
    out: Path = args.out
    work = out / "eval"
    work.mkdir(parents=True, exist_ok=True)
    policy_doc = json.loads(args.model.read_text())
    checkpoint = ROOT / policy_doc["checkpoint"]
    if hashlib.sha256(checkpoint.read_bytes()).hexdigest() != policy_doc["checkpoint_sha256"]:
        raise SystemExit("policy.json does not match its checkpoint hash")

    par = None
    if not args.skip_parity:
        seeds = list(range(2000, 2000 + args.parity_seeds))
        par = parity(args.model, checkpoint, seeds, fs, mf, work)
        print(f"parity: {par['identical']}/{par['episodes']} episodes identical (PyTorch vs exported Java policy)")
        if par["identical"] != par["episodes"]:
            raise SystemExit("exported policy diverges from the PyTorch checkpoint")

    by_policy = {}
    for pol in POLICIES:
        f = work / f"heldout_{pol}.jsonl"
        extra = ["--model", str(args.model)] if pol == "ppo" else []
        java("evaluate", "--policy", pol, *extra, "--seed-start", str(seed0), "--count", str(count),
             "--frame-skip", str(fs), "--max-frames", str(mf), "--out", str(f))
        java("replay-check", "--in", str(f), "--frame-skip", str(fs), "--max-frames", str(mf))
        by_policy[pol] = load_jsonl(f)

    rng = np.random.default_rng(20261222)
    val = load_jsonl(args.run / "validation.jsonl")
    sel = json.loads((args.run / "selected.json").read_text())
    today = dt.date.today().isoformat()
    commit = subprocess.run(["git", "rev-parse", "--short", "HEAD"], capture_output=True, text=True, cwd=ROOT).stdout.strip()
    all_scores = [e["score"] for p in POLICIES for e in by_policy[p]]
    edges = np.linspace(0, max(all_scores) * 1.0001 + 1, 21)
    results = {
        "available": True,
        "generated": today,
        "code_commit": commit,
        "protocol_version": proto["protocol_version"],
        "amendments": "evaluation/AMENDMENTS.md",
        "held_out_seeds": f"{seed0}-{seed0 + count - 1}",
        "episode_limit_seconds": mf / 60,
        "frame_skip": fs,
        "definitions": {
            "observation": env["observation"],
            "actions": env["actions"],
            "reward": env["reward"],
            "termination": env["termination"],
            "policies": {p: LABELS[p] for p in POLICIES},
            "scripted": "Hand-written rules using only the observation vector: dodge the nearest threatening bullet or diver, otherwise move under the best target column and fire.",
            "random": "Uniform random action each decision, seeded per episode; ignores the observation.",
            "noop": "Never moves or fires. A reference for the spawn-idling property of the original rules, not a baseline to beat.",
        },
        "checkpoint": {"file": policy_doc["checkpoint"], "sha256": policy_doc["checkpoint_sha256"],
                       "timesteps": policy_doc["timesteps"], "selection_rule": sel["rule"],
                       "selected_validation_mean_score": sel["selected"]["mean_score"],
                       "final_training_timesteps": sel["final_timesteps"],
                       "budget_timesteps": proto["training"]["budget_timesteps"]},
        "policies": {p: dict(label=LABELS[p], trained=(p == "ppo"), **summarise(by_policy[p], rng)) for p in POLICIES},
        "paired_score_differences": {f"ppo_minus_{b}": paired(by_policy["ppo"], by_policy[b], rng)
                                     for b in ("scripted", "random", "noop")},
        "score_histogram": {"edges": [float(x) for x in edges],
                            "counts": {p: np.histogram([e["score"] for e in by_policy[p]], bins=edges)[0].tolist()
                                       for p in POLICIES}},
        "training_curve": [{"timesteps": r["timesteps"], "mean_score": r["mean_score"], "median_score": r["median_score"],
                            "mean_lives_lost": r["mean_lives_lost"], "idle_fraction": r["idle_fraction"]} for r in val],
        "parity": par and {k: par[k] for k in ("seeds", "episodes", "identical")},
    }
    (out / "results.json").write_text(json.dumps(results, indent=1))
    (out / "replays.json").write_text(json.dumps({"replays": pick_replays(by_policy, fs, mf, today)}))
    if par:
        (work / "parity.json").write_text(json.dumps(par, indent=1))
    for p in POLICIES:
        s = results["policies"][p]["score"]
        print(f"{p:9s} mean {s['mean']:8.0f} [{s['ci95'][0]:.0f}, {s['ci95'][1]:.0f}]  median {s['median']:7.0f}  "
              f"survival {results['policies'][p]['survival']['mean_seconds']:.0f}s")
    for k, v in results["paired_score_differences"].items():
        print(f"{k}: {v['mean_difference']:.0f} [{v['ci95'][0]:.0f}, {v['ci95'][1]:.0f}]  W/T/L {v['wins']}/{v['ties']}/{v['losses']}")


if __name__ == "__main__":
    main()

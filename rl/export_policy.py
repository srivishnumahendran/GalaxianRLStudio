#!/usr/bin/env python3
"""Export an SB3 PPO checkpoint's actor network to the runtime format read by galaxian.policy.MlpPolicy.

    python rl/export_policy.py --checkpoint runs/ppo_v1/checkpoints/step_N.zip --out release/policy.json \
        --vectors release/policy_test_vectors.jsonl

Only the actor is exported (mlp_extractor.policy_net + action_net); the value network is not needed to act.
Test vectors are observations from real episodes on development seeds with PyTorch logits, so the
Java forward pass can be checked against PyTorch (Cli policy-check).
"""
from __future__ import annotations

import argparse
import hashlib
import json
import sys
from pathlib import Path

import numpy as np
import torch
from stable_baselines3 import PPO

sys.path.insert(0, str(Path(__file__).resolve().parent))
from galaxian_rl.javaenv import JavaBatch  # noqa: E402
from galaxian_rl.paths import PROTOCOL, ROOT  # noqa: E402


def f32(values) -> list:
    # float(np.float32) is exact in a double and repr round-trips, so Java's (float) parse is bit-exact.
    return [float(v) for v in np.asarray(values, dtype=np.float32).ravel()]


def actor_layers(model: PPO) -> list:
    pol = model.policy
    linears = [m for m in pol.mlp_extractor.policy_net if isinstance(m, torch.nn.Linear)]
    acts = [m for m in pol.mlp_extractor.policy_net if not isinstance(m, torch.nn.Linear)]
    if not all(isinstance(a, torch.nn.Tanh) for a in acts) or len(acts) != len(linears):
        raise SystemExit(f"unsupported actor architecture: {pol.mlp_extractor.policy_net}")
    layers = []
    for lin in linears + [pol.action_net]:
        w = lin.weight.detach().cpu().numpy()
        layers.append({"in": int(w.shape[1]), "out": int(w.shape[0]), "w": f32(w), "b": f32(lin.bias.detach().cpu().numpy())})
    return layers


def torch_logits(model: PPO, obs: np.ndarray) -> np.ndarray:
    with torch.no_grad():
        t = torch.as_tensor(obs, dtype=torch.float32)
        latent = model.policy.mlp_extractor.forward_actor(model.policy.extract_features(t, model.policy.pi_features_extractor))
        return model.policy.action_net(latent).numpy()


def collect_vectors(model: PPO, seeds, frame_skip: int, max_frames: int, every: int) -> list:
    rows = []
    batch = JavaBatch(1, frame_skip, max_frames)
    try:
        for seed in seeds:
            obs = batch.reset(0, seed)
            t = 0
            while True:
                logits = torch_logits(model, obs[None])[0]
                a = int(np.argmax(logits))
                if t % every == 0:
                    rows.append({"seed": seed, "t": t, "obs": f32(obs), "logits": f32(logits), "action": a})
                rec = batch.step([a])[0]
                t += 1
                if rec["term"] or rec["trunc"]:
                    break
                obs = rec["obs"]
    finally:
        batch.close()
    return rows


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--checkpoint", required=True, type=Path)
    ap.add_argument("--out", required=True, type=Path)
    ap.add_argument("--vectors", type=Path)
    ap.add_argument("--label", default="PPO (trained)")
    ap.add_argument("--vector-seeds", default="1000,1001,1002", help="development seeds for test vectors")
    ap.add_argument("--every", type=int, default=25)
    args = ap.parse_args()

    proto = json.loads(PROTOCOL.read_text())
    env = proto["environment"]
    model = PPO.load(args.checkpoint, device="cpu")
    digest = hashlib.sha256(args.checkpoint.read_bytes()).hexdigest()
    try:
        rel = str(args.checkpoint.resolve().relative_to(ROOT))
    except ValueError:
        rel = args.checkpoint.name
    doc = {
        "format": "galaxian-mlp-v1", "obs_dim": env["observation"]["dim"], "n_actions": len(env["actions"]),
        "activation": "tanh", "id": "ppo", "label": args.label,
        "checkpoint": rel, "checkpoint_sha256": digest, "timesteps": int(model.num_timesteps),
        "contract_version": env["contract_version"], "observation_version": env["observation"]["version"],
        "frame_skip": env["frame_skip"], "action_selection": "argmax of logits (greedy)",
        "layers": actor_layers(model),
    }
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(doc, separators=(",", ":")))
    print(f"wrote {args.out} ({args.out.stat().st_size} bytes) from {rel} sha256={digest[:12]} steps={doc['timesteps']}")
    if args.vectors:
        seeds = [int(s) for s in args.vector_seeds.split(",")]
        rows = collect_vectors(model, seeds, env["frame_skip"], env["max_frames"], args.every)
        with open(args.vectors, "w") as f:
            for r in rows:
                f.write(json.dumps(r, separators=(",", ":")) + "\n")
        print(f"wrote {len(rows)} test vectors to {args.vectors}")


if __name__ == "__main__":
    main()

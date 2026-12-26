#!/usr/bin/env python3
"""WebSocket load test for the running app (needs the `websockets` package).

    python tools/bench/load.py --url ws://127.0.0.1:8093/galaxian/ws --players 12 --agents 4 --seconds 60

Opens `players` human-play sessions that change their input every 250 ms, and `agents` live agent runs
(policy ppo, --agent-speed, default 1). Measures input -> acknowledged-frame latency for players and frame rate per
session. Prints one JSON summary line. Memory and CPU are sampled separately (docker stats).
"""
from __future__ import annotations

import argparse
import asyncio
import json
import random
import statistics
import time

import websockets


async def player(url: str, seconds: float, lat: list, frames: list, errors: list):
    try:
        async with websockets.connect(url, max_size=2**20) as ws:
            await ws.send(json.dumps({"t": "start", "mode": "play"}))
            sent = {}
            q = 0
            n = 0
            end = time.monotonic() + seconds
            next_input = time.monotonic()
            while time.monotonic() < end:
                now = time.monotonic()
                if now >= next_input:
                    q += 1
                    sent[q] = now
                    await ws.send(json.dumps({"t": "input", "m": random.choice([0, 1, 2, 4, 5, 6]), "q": q}))
                    next_input = now + 0.25
                try:
                    msg = json.loads(await asyncio.wait_for(ws.recv(), timeout=0.05))
                except asyncio.TimeoutError:
                    continue
                if msg.get("t") == "frame":
                    n += 1
                    a = msg.get("ack")
                    if a in sent:
                        lat.append((time.monotonic() - sent.pop(a)) * 1000)
                        for k in [k for k in sent if k < a]:
                            sent.pop(k)
                elif msg.get("t") == "ended":
                    await ws.send(json.dumps({"t": "restart"}))
                elif msg.get("t") == "error":
                    errors.append(msg.get("message"))
            frames.append(n / seconds)
    except Exception as e:  # noqa: BLE001
        errors.append(repr(e))


async def agent(url: str, seconds: float, policy: str, speed: float, frames: list, errors: list):
    try:
        async with websockets.connect(url, max_size=2**20) as ws:
            await ws.send(json.dumps({"t": "start", "mode": "agent", "policy": policy, "speed": speed}))
            n = 0
            end = time.monotonic() + seconds
            while time.monotonic() < end:
                try:
                    msg = json.loads(await asyncio.wait_for(ws.recv(), timeout=0.5))
                except asyncio.TimeoutError:
                    continue
                if msg.get("t") == "frame":
                    n += 1
                elif msg.get("t") == "ended":
                    await ws.send(json.dumps({"t": "restart"}))
                elif msg.get("t") == "error":
                    errors.append(msg.get("message"))
            frames.append(n / seconds)
    except Exception as e:  # noqa: BLE001
        errors.append(repr(e))


async def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--url", default="ws://127.0.0.1:8093/galaxian/ws")
    ap.add_argument("--players", type=int, default=12)
    ap.add_argument("--agents", type=int, default=4)
    ap.add_argument("--policy", default="ppo")
    ap.add_argument("--seconds", type=float, default=60)
    ap.add_argument("--agent-speed", type=float, default=1)
    a = ap.parse_args()
    lat, pf, af, errors = [], [], [], []
    tasks = [player(a.url, a.seconds, lat, pf, errors) for _ in range(a.players)]
    tasks += [agent(a.url, a.seconds, a.policy, a.agent_speed, af, errors) for _ in range(a.agents)]
    await asyncio.gather(*tasks)
    q = lambda xs, p: round(statistics.quantiles(xs, n=100)[p - 1], 1) if len(xs) > 2 else None  # noqa: E731
    print(json.dumps({
        "players": a.players, "agents": a.agents, "agent_speed": a.agent_speed, "seconds": a.seconds,
        "input_to_frame_ms": {"n": len(lat), "p50": q(lat, 50), "p95": q(lat, 95), "p99": q(lat, 99),
                              "max": round(max(lat), 1) if lat else None},
        "player_fps_mean": round(statistics.mean(pf), 1) if pf else None,
        "agent_fps_mean": round(statistics.mean(af), 1) if af else None,
        "errors": errors[:5], "error_count": len(errors),
    }))


if __name__ == "__main__":
    asyncio.run(main())

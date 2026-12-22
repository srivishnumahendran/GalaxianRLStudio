"""Batched adapter to the Java simulation (galaxian.rl.EnvServer).

One JVM process hosts N independent environments; one pipe round trip steps all N.
The binary protocol is documented in engine/src/main/java/galaxian/rl/EnvServer.java.
"""
from __future__ import annotations

import os
import struct
import subprocess
from typing import Any, Iterable, Sequence

import gymnasium as gym
import numpy as np
from stable_baselines3.common.vec_env.base_vec_env import VecEnv

from .paths import ENGINE_JAR

MAGIC = 0x584C4147
CONTRACT_VERSION = 1


class JavaBatch:
    """Raw access to a batch of Java environments (no auto-reset)."""

    def __init__(self, num_envs: int, frame_skip: int, max_frames: int, jar: os.PathLike | None = None,
                 java: str = "java"):
        jar = str(jar or ENGINE_JAR)
        if not os.path.exists(jar):
            raise FileNotFoundError(f"{jar} missing: build it with ./mvnw -q -pl engine package -DskipTests")
        self.proc = subprocess.Popen(
            [java, "-XX:+UseSerialGC", "-Xmx256m", "-jar", jar, "envserver", "--num-envs", str(num_envs),
             "--frame-skip", str(frame_skip), "--max-frames", str(max_frames)],
            stdin=subprocess.PIPE, stdout=subprocess.PIPE, bufsize=0)
        hdr = self._read(36)
        (magic, contract, self.obs_dim, self.n_actions, self.num_envs, self.frame_skip, self.max_frames,
         n_metrics, name_len) = struct.unpack("<9i", hdr)
        if magic != MAGIC or contract != CONTRACT_VERSION:
            raise RuntimeError(f"unexpected env server handshake magic={magic:#x} contract={contract}")
        self.metric_names = self._read(name_len).decode("utf-8").split(",")
        assert len(self.metric_names) == n_metrics
        self.n_metrics = n_metrics
        self._record = self.obs_dim * 4 + 8 + n_metrics * 4
        self._dtype = np.dtype([("obs", "<f4", (self.obs_dim,)), ("reward", "<f4"), ("term", "u1"),
                                ("trunc", "u1"), ("pad", "u1", (2,)), ("metrics", "<f4", (n_metrics,))])
        assert self._dtype.itemsize == self._record

    def _read(self, n: int) -> bytes:
        buf = bytearray()
        while len(buf) < n:
            chunk = self.proc.stdout.read(n - len(buf))
            if not chunk:
                raise EOFError("Java env server closed the pipe (see its stderr)")
            buf.extend(chunk)
        return bytes(buf)

    def reset(self, env: int, seed: int) -> np.ndarray:
        self.proc.stdin.write(b"R" + struct.pack("<iq", env, seed))
        return np.frombuffer(self._read(self.obs_dim * 4), dtype="<f4").copy()

    def step(self, actions: Sequence[int]) -> np.ndarray:
        a = np.asarray(actions, dtype=np.uint8)
        if a.shape != (self.num_envs,) or (a >= self.n_actions).any():
            raise ValueError(f"bad actions {actions}")
        self.proc.stdin.write(b"S" + a.tobytes())
        return np.frombuffer(self._read(self._record * self.num_envs), dtype=self._dtype).copy()

    def close(self) -> None:
        if self.proc.poll() is None:
            try:
                self.proc.stdin.write(b"Q")
                self.proc.stdin.flush()
                self.proc.wait(timeout=5)
            except Exception:
                self.proc.kill()


class SeedSchedule:
    """Deterministic episode seeds: base, base+1, ... shared across all environments of a batch."""

    def __init__(self, base: int, limit: int | None = None):
        self.next_seed = base
        self.base = base
        self.limit = limit

    def take(self) -> int:
        s = self.next_seed
        self.next_seed += 1
        if self.limit is not None and s >= self.base + self.limit:
            raise RuntimeError("seed range exhausted")
        return s


class GalaxianVecEnv(VecEnv):
    """Stable-Baselines3 VecEnv over a JavaBatch, with auto-reset from a seed schedule.

    infos of a finished episode carry: terminal_observation, TimeLimit.truncated, episode (r, l)
    and game (the Java episode metrics: score, frames, kills, ...).
    """

    def __init__(self, num_envs: int, frame_skip: int, max_frames: int, seeds: SeedSchedule, **kw):
        self.batch = JavaBatch(num_envs, frame_skip, max_frames, **kw)
        obs_space = gym.spaces.Box(-5.0, 5.0, shape=(self.batch.obs_dim,), dtype=np.float32)
        act_space = gym.spaces.Discrete(self.batch.n_actions)
        super().__init__(num_envs, obs_space, act_space)
        self.seeds = seeds
        self._actions = None
        self._returns = np.zeros(num_envs)
        self._lengths = np.zeros(num_envs, dtype=np.int64)
        self.episode_seeds = [0] * num_envs

    def reset(self):
        obs = np.zeros((self.num_envs, self.batch.obs_dim), dtype=np.float32)
        for i in range(self.num_envs):
            self.episode_seeds[i] = self.seeds.take()
            obs[i] = self.batch.reset(i, self.episode_seeds[i])
        self._returns[:] = 0
        self._lengths[:] = 0
        return obs

    def step_async(self, actions):
        self._actions = actions

    def step_wait(self):
        rec = self.batch.step(self._actions)
        obs = rec["obs"].copy()
        rewards = rec["reward"].astype(np.float32)
        term = rec["term"].astype(bool)
        trunc = rec["trunc"].astype(bool)
        dones = term | trunc
        self._returns += rewards
        self._lengths += 1
        infos: list[dict[str, Any]] = [{} for _ in range(self.num_envs)]
        for i in np.nonzero(dones)[0]:
            game = dict(zip(self.batch.metric_names, rec["metrics"][i].tolist()))
            game["seed"] = self.episode_seeds[i]
            infos[i] = {
                "terminal_observation": obs[i].copy(),
                "TimeLimit.truncated": bool(trunc[i] and not term[i]),
                "episode": {"r": float(self._returns[i]), "l": int(self._lengths[i])},
                "game": game,
            }
            self.episode_seeds[i] = self.seeds.take()
            obs[i] = self.batch.reset(int(i), self.episode_seeds[i])
            self._returns[i] = 0
            self._lengths[i] = 0
        return obs, rewards, dones, infos

    def close(self):
        self.batch.close()

    # The remaining VecEnv methods are not meaningful for a remote batch.
    def get_attr(self, attr_name, indices=None):
        return [None for _ in self._idx(indices)]

    def set_attr(self, attr_name, value, indices=None):
        pass

    def env_method(self, method_name, *args, indices=None, **kwargs):
        return [None for _ in self._idx(indices)]

    def env_is_wrapped(self, wrapper_class, indices=None):
        return [False for _ in self._idx(indices)]

    def seed(self, seed=None):
        return [None] * self.num_envs

    def _idx(self, indices) -> Iterable[int]:
        if indices is None:
            return range(self.num_envs)
        if isinstance(indices, int):
            return [indices]
        return indices


def run_episodes(policy_fn, seeds: Sequence[int], frame_skip: int, max_frames: int, num_envs: int = 8):
    """Plays one episode per seed with policy_fn(obs_batch)->actions; returns metric dicts in seed order.

    Used for validation during training and for the PyTorch parity check. Each record also holds
    the action string, so the Java side can verify it by re-simulation (Cli replay-check).
    Slots with no seeds left keep playing a padding episode whose output is ignored.
    """
    seeds = list(seeds)
    n = min(num_envs, len(seeds))
    batch = JavaBatch(n, frame_skip, max_frames)
    try:
        queue = list(seeds)
        current: list[int | None] = [None] * n
        obs = np.zeros((n, batch.obs_dim), dtype=np.float32)
        actions_log: dict[int, list[int]] = {}
        results: dict[int, dict] = {}
        for i in range(n):
            current[i] = queue.pop(0)
            obs[i] = batch.reset(i, current[i])
            actions_log[current[i]] = []
        active = n
        while active > 0:
            acts = np.asarray(policy_fn(obs), dtype=np.int64)
            for i in range(n):
                if current[i] is None:
                    acts[i] = 0
            # finished slots are reset to a dummy seed and their output ignored
            rec = batch.step(acts)
            for i in range(n):
                if current[i] is None:
                    if rec["term"][i] or rec["trunc"][i]:
                        batch.reset(i, 0)  # padding episode finished: restart it
                    continue
                actions_log[current[i]].append(int(acts[i]))
                obs[i] = rec["obs"][i]
                if rec["term"][i] or rec["trunc"][i]:
                    m = dict(zip(batch.metric_names, rec["metrics"][i].tolist()))
                    m["seed"] = current[i]
                    m["terminated"] = bool(rec["term"][i])
                    m["truncated"] = bool(rec["trunc"][i])
                    m["actions"] = "".join(map(str, actions_log[current[i]]))
                    results[current[i]] = m
                    if queue:
                        current[i] = queue.pop(0)
                        actions_log[current[i]] = []
                    else:
                        current[i] = None
                        active -= 1
                    obs[i] = batch.reset(i, current[i] if current[i] is not None else 0)
        return [results[s] for s in seeds]
    finally:
        batch.close()

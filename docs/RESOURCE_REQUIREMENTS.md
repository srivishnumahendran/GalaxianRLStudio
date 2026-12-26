# Resource requirements

The public web app and offline training are separate workloads, with separate dependencies. Only
the web app would ever be hosted. **All figures were measured on a Mac with Docker Desktop, not on a
cloud server.** Unknown values are marked *pending*, never zero. Evidence:
[`evidence/resource_benchmark_2026-12-26.txt`](evidence/resource_benchmark_2026-12-26.txt).

## 1. Public web app (container `galaxian-rl-studio:0.1.0`)

| Item | Value | Basis |
|---|---|---|
| Image | 316 MB uncompressed (Temurin 21 JRE on Alpine, plus a 10 MB jar) | measured |
| Model | 614 KB `policy.json` (2×128 MLP), run in plain Java; no PyTorch | measured |
| Idle memory, whole container | 142 MiB (cgroup 153 MB) | measured, Mac Docker |
| Peak memory, whole container | 189 MiB (cgroup `memory.peak` 197.8 MB) over runs of 16 and 32 concurrent sessions | measured, Mac Docker, contended |
| CPU | idle 1%; 16 sessions: mean 21–32% of one core (peaks 78–96%); 32 sessions: mean 33% (peak 80%) | measured, Mac Docker, contended |
| Latency, input → acknowledged frame | 16 sessions: p50 16 ms, p95 18–59 ms; 32 sessions: p50 16 ms, p95 20 ms. One frame at 60 Hz is 16.7 ms | measured on loopback, contended |
| Frame rate | 59.6–60.0 fps per session at 16 and 32 sessions; 0 dropped frames | measured |
| Simulation tick | mean 2.2–2.7 ms of the 16.7 ms budget at 16–32 sessions; one 398 ms outlier during warm-up | measured |
| Persistent storage | none: no volume, nothing written. Logs capped at 30 MB by Docker rotation | by design |
| Temporary storage | 16 MB tmpfs `/tmp` (not used by the app) | by design |
| Retention | nothing stored server-side; sessions are in memory only. The best score lives in the visitor's browser | by design |
| GPU | none | – |
| Background processes | none (one JVM; one tick thread) | by design |
| External APIs | none; no fonts, CDNs or analytics | by design |
| URL path | `/galaxian/` (configurable `GRS_BASE_PATH`) | – |
| Health | `/galaxian/api/health` (liveness), `/galaxian/api/ready` | – |

**Recommended allocation:**

* **Minimum:** 256 MiB memory limit and 0.5 CPU, which keeps about 1.35× headroom over the measured
  peak at the default limits (16 sessions, 4 agent runs). This is an estimate.
* **Comfortable:** 384 MiB and 1 CPU, the Compose default. That is the setting that was measured.

The app's cost grows with concurrent connections, not with page views: each session costs about
0.1 ms of simulation per tick. The defaults cap the server at 16 connections and 4 agent runs.

**Uncertainty:**

* **Contention:** another project's containers were running during the load tests, including an
  ollama container (started 18:39 local, before the runs). Ollama was observed at about 605% CPU
  and 3.5 GiB just after the runs; its load during the runs was not sampled. The CPU and latency
  figures are therefore **contended observations** under these conditions. They are not established
  upper or lower bounds, because the size of the contention's effect is unknown. An uncontended
  re-measurement is pending.
* **Same-machine load generator:** the Python load generator ran on the same Mac, which adds to the
  contention.
* **Cloud CPUs differ:** the app is single-thread-bound on its tick thread, so per-core speed matters.
  Throughput on a small cloud vCPU is pending.
* **Real-network latency** is pending. Only loopback was measured.

## 2. Offline training and evaluation (never hosted)

| Item | Value | Basis |
|---|---|---|
| Hardware | laptop CPU: Intel i9-8950HK (6C/12T), 32 GB; no GPU | – |
| Training run | 30.0M agent steps in about 1 h 56 min of compute (two sessions: ~61 + 54.5 min); 3.4–7.7k steps/s with 16 environments | measured (macOS native) |
| Training memory | 640 MiB peak RSS (Python + Java environment server + validation JVM) | measured with a 200k-step run (macOS native) |
| Held-out evaluation | 800 episodes (4 policies × 200) in about 35 s with 6 threads; complete release build about 2 min | measured |
| Disk | 46 MB for 62 checkpoints; 957 MB Python environment; 5.7 MB release | measured |
| Dependencies | Python 3, PyTorch 2.2.2 (CPU), Stable-Baselines3 2.3.2, Gymnasium 0.29.1, NumPy 1.26.4, JDK 11+ | – |
| Cost | A$0: local machine only, no cloud, no paid APIs | – |

**Recommended allocation:**

* 4 cores and 2 GB for a full training run of about 2 hours.
* Not for the shared web host: run it on a workstation.

Training memory in Docker was not measured; it is pending. Checkpoints are SB3 zips containing
pickled objects, so load them only on a trusted machine.

## Register contribution

The values above are in `resource-register.d/GalaxianRLStudio.csv`, in the owner's common projects
directory. That file lives outside the repository, follows the 29-column schema, and has separate rows for the
public app and for offline training. It has **not** been merged into `PROJECT_RESOURCE_REGISTER.csv`:
that aggregate is edited by a different session. The contribution is **final as of 2026-12-26**
(local milestone closed) and ready for consolidation. The CPU and latency values in it carry the
same contended-observation caveat as above.

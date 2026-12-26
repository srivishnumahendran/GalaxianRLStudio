# Simulation and environment contract

## One authoritative simulation

`engine/src/main/java/galaxian/sim/GalaxianSim.java` ports the rules of the original Team 38 game:
`GameUpdater`, `GameInitializer`, `Model` and the classes in `src/galaxian/object/**`. It has no
display, OpenGL or audio dependencies. Every consumer drives this one class:

| Consumer | Entry point |
|---|---|
| Browser play, live agent runs, saved replays | `server/` → `GameSession` → `GalaxianSim` / `FrameDriver` |
| Training (Python) | `rl/galaxian_rl/javaenv.py` → `galaxian.rl.EnvServer` (pipe) → `GalaxianEnv` |
| Batch evaluation | `galaxian.rl.Cli evaluate` → `EpisodeRunner` |
| Fidelity check | `tools/fidelity/run.sh` runs the original classes next to the port |

There is no second implementation of the game in Python or JavaScript. The browser only draws the
snapshots it receives.

### Separation of concerns

* **State and rules:** `GalaxianSim` and the object classes `Player`, `Enemy` (`BlueEnemy`, `PurpleEnemy`,
  `RedEnemy`, `FlagShip`), `PlayerBullet` and `EnemyBullet`.
* **Actions:** `Action` maps a bit mask (LEFT=1, RIGHT=2, FIRE=4) to six discrete agent actions.
  Humans send masks; agents choose one of the 6 actions.
* **Time:** one `step(mask)` is one frame of the original 60 FPS loop. Millisecond timers are converted
  to frames and keep the original strict `>` comparisons. For example, "more than 5000 ms" becomes
  "more than 300 frames".
* **Randomness:** the original created `new Random()` for the game updater and for every enemy. The port
  does the same, but seeds each generator from the episode seed (`SeedMix.stream(seed, k)`), so an
  episode is a pure function of its seed and inputs.
* **Rendering and audio:** these live outside the engine. `Snapshot` encodes the visible state as compact
  JSON with sound cues, and the browser draws it with the original sprites and plays the original sounds.
* **No shared mutable static state.** The original kept the model and the enemy bullet list in static
  fields. The port holds everything per instance, so many environments run independently in one JVM.
  `SimulationTest.interleavedInstancesAreIndependent` and `parallelThreadsMatchSequentialResults` check this.

## Deliberate rule changes

All other mechanics are unchanged: formation sway, dive paths, homing, bullet inheritance, flagship
escorts, scoring (base value in formation, double while diving, random flagship bonus of
150/200/300/800), respawn and level-up timers, the one-shot-on-screen limit and the movement bounds.

1. **The episode terminates on the frame the last life is lost.** The original simulated another
   4 s before the restart screen. Nothing can score in that window except in the edge case of change 2.
   The browser still plays out the 4 s game-over delay for presentation.
2. **Level transition while the ship is destroyed.** If a level transition finished while the ship was
   destroyed, the original `levelUpHandler` would dereference the missing ship. That is a
   NullPointerException by code inspection; it was not observed in the fidelity runs. The port starts
   the new level with a fresh ship at the spawn point, as the original initialiser does before it copies
   the ship.
3. **A level transition never starts a new level with zero lives**, because of change 1. The original
   could do this for up to 4 s before it switched to the restart screen.

Presentation-only behaviour is not simulated: the start/intro screen, star field, explosion animation
timing and the high-score table. The browser reproduces these visually.

### Known property of the original rules

A ship that never leaves the spawn point is almost never hit on level 1, because diving enemies
overshoot it. The fidelity harness confirms the original behaves the same way. It is a property of
the original game, not a porting bug. It is why survival is never treated as success on its own: the
reward has no survival term, and results always show the do-nothing reference and the idle fraction.

## Fidelity check

`tools/fidelity/run.sh` copies the original `src/galaxian` sources to a temporary directory. It
rewrites only the clock (`System.currentTimeMillis` → a fake frame clock) and `new Random()`
(→ the same seeded streams), compiles them against display stubs, and runs them beside the port
under identical inputs. It compares ship, bullets, every enemy (position, rotation, state), score,
lives and level on every frame.

Result recorded in `docs/evidence/fidelity.txt`: 36 episodes (seeds 1000–1011 × random, scripted
and idle inputs), 596,903 frames, **0 mismatches**, levels up to 6. CI runs the check on every push.

## Environment contract (version 1)

| Item | Definition |
|---|---|
| `reset(seed)` | New episode. The seed fully determines the episode, given the actions. |
| `step(action)` | Holds one of 6 actions for `frame_skip` = 4 frames (15 decisions per second). |
| Observation | 103 floats, version 1, clipped to [-5, 5] ([`Observation.java`](../engine/src/main/java/galaxian/sim/Observation.java)): 13 globals; 10 convoy columns × (count, dx, lowest y); 6 nearest out-of-formation enemies × (present, dx, dy, vx, vy); 6 nearest enemy bullets × (present, dx, dy, vx, vy). |
| Reward | 0.01 × score gained − 2.0 × lives lost, summed over the 4 frames. No survival bonus. |
| Terminated | The last of 3 lives is lost. |
| Truncated | 18,000 frames (5 minutes of game time). |
| Metrics | Score, frames, lives lost, deaths by cause, kills by type, diving kills, flagship bonus points, shots fired/hit, accuracy, levels cleared, max level, frames alive/moving, idle fraction (`EpisodeMetrics`). |
| Snapshot | Compact JSON of the visible state (`Snapshot`). |

Game score and shaped reward are always reported separately. The Python adapter talks to
`EnvServer` over a little-endian binary pipe. One process hosts N environments and one round trip
steps all of them, so no process is launched per step. The protocol is documented at the top of
`EnvServer.java`.

## Tests

`engine/src/test`: determinism (same seed and inputs give identical runs), controls and movement
bounds, collisions, scoring (formation vs diving, flagship bonus), the one-shot limit, respawn,
termination and truncation, reset isolation between instances, observation validity (finite,
within bounds, slot ordering), Slick geometry parity, frame driver vs batch runner parity, replay
re-simulation and an EnvServer protocol round trip.

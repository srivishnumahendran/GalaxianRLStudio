# The original game

The Team 38 desktop game is kept unchanged: `src/galaxian/**` (22 classes), `resources/`, the
bundled `slick2D/` and `lwjgl-2.9.3/` libraries, and the original README, now
[`ORIGINAL_README.md`](ORIGINAL_README.md).

## Command-line build (no IDE)

```bash
tools/original/build-and-run.sh          # compile into build/original, then run
tools/original/build-and-run.sh --build  # compile only
```

The script compiles against `slick2D/lib/{slick,lwjgl,lwjgl_util,jinput,jogg,jorbis}.jar`. It runs
`galaxian.main.Main` with the LWJGL 2.9.3 natives for the current OS, from `resources/`, because the
game loads `images/…` and `audio/…` relative to the working directory. `slick2D/build.xml` builds
the Slick library itself, not this game.

## Status (checked 2026-12-26, macOS 15.7, Intel, JDK 13.0.1)

* **Build:** all 22 classes compile with `javac` 13.
* **Run:** the game starts (Slick build #237, LWJGL 2.9.2), opens its 480×640 window (scaled from the
  800×1100 world) and runs the intro screen at 61 FPS. Screenshot:
  [`evidence/original_game_macos.png`](evidence/original_game_macos.png). The run was time-limited and
  automated, so no one played it interactively.
* **Native limitations:**
  * LWJGL 2.9.3 ships x86/x86-64 natives only. Apple-silicon Macs need an x86-64 JDK under Rosetta.
  * The original README asks for JDK 10+. JDK 10 cannot run classes compiled by a newer `javac`, so
    compile and run with the same JDK.
  * JInput prints "Failed to enumerate device" for HID devices on macOS. This is harmless: the keyboard
    is read through LWJGL.
  * The code loads `images/points.png`, `images/highScore.png` and `audio/Galaxian_start.wav`, but the
    files are named `Points.png`, `highScore.PNG` and `Galaxian_Start.wav`. That works on the
    case-insensitive macOS and Windows file systems but fails on Linux. The files are left unchanged;
    the web frontend uses the real file names.
  * During this project, `lwjgl-2.9.3/native/macosx/libjinput-osx.dylib` disappeared from the working
    copy for an unknown reason. It was restored from the first commit, and its SHA-256 matches the
    identical `slick2D/libjinput-osx.dylib`.
* **Rules:** the headless port reproduces the original frame for frame. See [`SIMULATION.md`](SIMULATION.md).

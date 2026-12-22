#!/usr/bin/env bash
# Differential fidelity check: original game classes (src/galaxian) vs the headless port.
# The original sources are copied to a temporary directory and rewritten so that
#   System.currentTimeMillis()/nanoTime() -> a fixed-step 60 FPS clock, and
#   new Random() in Enemy/GameUpdater      -> seeded streams (galaxian.sim.SeedMix),
# then compiled against display/audio stubs plus the port's vendored Slick geometry.
# Nothing in src/ is modified. Usage: tools/fidelity/run.sh [seeds] [maxFrames]
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
ENGINE="$ROOT/engine/target/classes"
[ -d "$ENGINE/galaxian/sim" ] || { echo "build the engine first: ./mvnw -q -pl engine compile" >&2; exit 2; }
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
mkdir -p "$WORK/src" "$WORK/classes"
cp -R "$ROOT/src/galaxian" "$WORK/src/"
rm "$WORK/src/galaxian/main/Main.java"   # replaced by a stub holding only the static model
find "$WORK/src" -name '*.java' -print0 | xargs -0 perl -pi -e \
  's/System\.currentTimeMillis\(\)/galaxian.fidelity.FakeRuntime.millis()/g; s/System\.nanoTime\(\)/galaxian.fidelity.FakeRuntime.nanos()/g'
perl -pi -e 's/new Random\(\)/galaxian.fidelity.FakeRuntime.newRandom()/g' \
  "$WORK/src/galaxian/object/enemy/Enemy.java" "$WORK/src/galaxian/util/updater/GameUpdater.java"
javac -nowarn -encoding UTF-8 -d "$WORK/classes" -cp "$ENGINE" \
  $(find "$ROOT/tools/fidelity/stubs" "$ROOT/tools/fidelity/harness" "$WORK/src" -name '*.java') 2>&1 | grep -v '^Note:' || true
java -cp "$WORK/classes:$ENGINE" galaxian.fidelity.OriginalVsPort "${1:-10}" "${2:-18000}"

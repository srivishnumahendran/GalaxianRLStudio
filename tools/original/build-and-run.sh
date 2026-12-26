#!/usr/bin/env bash
# Command-line build of the ORIGINAL desktop game (Slick2D + LWJGL 2.9.3), without an IDE.
#   tools/original/build-and-run.sh            build, then run
#   tools/original/build-and-run.sh --build    build only
# Needs a JDK 8-13: LWJGL 2.9.3 natives are old, and on recent macOS the window may not appear
# (see docs/ORIGINAL_GAME.md). slick2D/build.xml builds the Slick library, not this game.
set -euo pipefail
cd "$(dirname "$0")/../.."
OUT="${OUT:-build/original}"
CP="slick2D/lib/slick.jar:slick2D/lib/lwjgl.jar:slick2D/lib/lwjgl_util.jar:slick2D/lib/jinput.jar:slick2D/lib/jogg-0.0.7.jar:slick2D/lib/jorbis-0.0.15.jar"
mkdir -p "$OUT"
OUT="$(cd "$OUT" && pwd)"
ROOT="$(pwd)"
javac -nowarn -encoding UTF-8 -cp "$CP" -d "$OUT" $(find src -name '*.java')
echo "compiled $(find "$OUT" -name '*.class' | wc -l | tr -d ' ') classes into $OUT"
[[ "${1:-}" == "--build" ]] && exit 0
case "$(uname -s)" in
  Darwin) NATIVE=lwjgl-2.9.3/native/macosx ;;
  Linux)  NATIVE=lwjgl-2.9.3/native/linux ;;
  *)      NATIVE=lwjgl-2.9.3/native/windows ;;
esac
# Resources are loaded relative to the working directory ("images/...", "audio/...").
cd resources
exec java -Djava.library.path="$ROOT/$NATIVE" -cp "$OUT:$(echo "$CP" | sed "s#slick2D/#$ROOT/slick2D/#g")" galaxian.main.Main

import os
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
# GALAXIAN_ENGINE_JAR pins a copy of the engine jar, so long runs are unaffected by rebuilds.
ENGINE_JAR = Path(os.environ.get("GALAXIAN_ENGINE_JAR", ROOT / "engine" / "target" / "galaxian-engine.jar"))
PROTOCOL = ROOT / "evaluation" / "protocol.json"

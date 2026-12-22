from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ENGINE_JAR = ROOT / "engine" / "target" / "galaxian-engine.jar"
PROTOCOL = ROOT / "evaluation" / "protocol.json"

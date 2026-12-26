#!/usr/bin/env bash
# Builds release/ from a finished training run (needs .venv-train and the engine jar).
#   tools/make_release.sh runs/ppo_v1
set -euo pipefail
cd "$(dirname "$0")/.."
RUN="${1:-runs/ppo_v1}"
PY="${PY:-.venv-train/bin/python}"
CKPT="$RUN/$($PY -c "import json,sys;print(json.load(open('$RUN/selected.json'))['selected']['checkpoint'])")"
echo "selected checkpoint: $CKPT"
mkdir -p release/training
cp "$CKPT" release/ppo_checkpoint.zip
$PY rl/export_policy.py --checkpoint "$CKPT" --out release/policy.json --vectors release/policy_test_vectors.jsonl
java -jar engine/target/galaxian-engine.jar policy-check --model release/policy.json --vectors release/policy_test_vectors.jsonl
$PY rl/evaluate.py --model release/policy.json --run "$RUN" --out release
cp "$RUN/validation.jsonl" "$RUN/selected.json" "$RUN/config.json" release/training/
[ -f "$RUN/selected_session1.json" ] && cp "$RUN/selected_session1.json" release/training/
gzip -9 -c "$RUN/train_episodes.csv" > release/training/train_episodes.csv.gz
(cd release && find . -type f ! -name SHA256SUMS ! -name README.md ! -name MODEL_CARD.md | sed 's#^\./##' | sort | xargs shasum -a 256 > SHA256SUMS)
echo "release/ ready:"; du -sh release/* release/eval release/training

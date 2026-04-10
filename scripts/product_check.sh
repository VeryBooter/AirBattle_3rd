#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT_DIR"

out_dir="${1:-build/reports/product}"

./scripts/run_tests.sh
./scripts/product_smoke.sh "$out_dir"

echo "[ok] Product verification completed."

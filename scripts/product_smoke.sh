#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT_DIR"

out_dir="${1:-build/reports/product}"
mkdir -p "$out_dir"

./scripts/check_assets.sh

./scripts/run_scenario.sh \
  --scenario clean_intercept \
  --duration 30 \
  --seed 7 \
  --show-events \
  --no-run-history \
  --report-events 30 \
  --report-json "$out_dir/clean_intercept_report.json" \
  --report-md "$out_dir/clean_intercept_report.md"

./scripts/run_scenario.sh \
  --scenario ew_multi_vector \
  --duration 45 \
  --seed 149 \
  --show-events \
  --no-run-history \
  --report-events 30 \
  --report-json "$out_dir/ew_multi_vector_report.json" \
  --report-md "$out_dir/ew_multi_vector_report.md"

./scripts/run_scenario.sh --export-catalog-json "$out_dir/scenario_catalog.json"

echo "[ok] Product smoke outputs generated at: $out_dir"

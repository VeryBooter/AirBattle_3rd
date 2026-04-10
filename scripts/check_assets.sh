#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT_DIR"

manifest_path="${1:-assets/manifest.properties}"
./scripts/run_scenario.sh --validate-assets --asset-manifest "$manifest_path"

echo "[ok] Asset manifest validation passed: $manifest_path"

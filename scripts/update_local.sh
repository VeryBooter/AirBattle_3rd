#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT_DIR"

install_dir="${1:-local_install}"
bundle_zip="${2:-build/release/airbattle-offline-bundle.zip}"

install_dir_abs="$(cd "$(dirname "$install_dir")" && pwd)/$(basename "$install_dir")"
timestamp="$(date +%Y%m%d_%H%M%S)"

if [[ -d "$install_dir_abs/app" ]]; then
  backup_dir="$install_dir_abs/backups/$timestamp"
  mkdir -p "$(dirname "$backup_dir")"
  mv "$install_dir_abs/app" "$backup_dir"
  echo "[info] previous app backed up at: $backup_dir"
fi

"$ROOT_DIR/scripts/install_local.sh" "$install_dir_abs" "$bundle_zip"

if [[ -d "$install_dir_abs/backups" ]]; then
  # Keep only 3 most recent backups.
  idx=0
  while IFS= read -r backup; do
    if [[ "$idx" -ge 3 ]]; then
      rm -rf "$backup"
    fi
    idx=$((idx + 1))
  done < <(find "$install_dir_abs/backups" -mindepth 1 -maxdepth 1 -type d | sort -r)
fi

echo "[ok] Local update completed: $install_dir_abs"

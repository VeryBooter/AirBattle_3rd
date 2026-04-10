#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT_DIR"

install_dir="${1:-local_install}"
bundle_zip="${2:-build/release/airbattle-offline-bundle.zip}"

if [[ ! -f "$bundle_zip" ]]; then
  echo "[error] bundle zip not found: $bundle_zip" >&2
  echo "[hint] run ./scripts/release_bundle.sh first." >&2
  exit 1
fi

install_dir_abs="$(cd "$(dirname "$install_dir")" && pwd)/$(basename "$install_dir")"
bundle_abs="$(cd "$(dirname "$bundle_zip")" && pwd)/$(basename "$bundle_zip")"

mkdir -p "$install_dir_abs/shared/user_data"
rm -rf "$install_dir_abs/app"
mkdir -p "$install_dir_abs/app"

(cd "$install_dir_abs/app" && jar --extract --file "$bundle_abs")

if [[ -d "$install_dir_abs/app/bin" ]]; then
  chmod +x "$install_dir_abs"/app/bin/* 2>/dev/null || true
fi
if [[ -d "$install_dir_abs/app/scripts" ]]; then
  chmod +x "$install_dir_abs"/app/scripts/*.sh 2>/dev/null || true
fi

entrypoint_rel="app/bin/run.sh"
if [[ ! -f "$install_dir_abs/$entrypoint_rel" ]]; then
  alt_entrypoint="$(find "$install_dir_abs/app/bin" -mindepth 1 -maxdepth 1 -type f | sort | head -n 1 || true)"
  if [[ -z "$alt_entrypoint" ]]; then
    echo "[error] no executable entrypoint found under $install_dir_abs/app/bin" >&2
    exit 1
  fi
  entrypoint_rel="${alt_entrypoint#"$install_dir_abs/"}"
fi
chmod +x "$install_dir_abs/$entrypoint_rel" 2>/dev/null || true

launcher="$install_dir_abs/run.sh"
cat > "$launcher" <<'EOF'
#!/usr/bin/env bash
set -euo pipefail
ROOT_DIR="$(cd "$(dirname "$0")" && pwd)"
ENTRYPOINT_REL="__ENTRYPOINT_REL__"
exec "$ROOT_DIR/$ENTRYPOINT_REL" --user-data-dir "$ROOT_DIR/shared/user_data" "$@"
EOF
sed -i.bak "s#__ENTRYPOINT_REL__#$entrypoint_rel#g" "$launcher"
rm -f "$launcher.bak"
chmod +x "$launcher"

echo "[ok] Local install completed: $install_dir_abs"
echo "[ok] Launch with: $install_dir_abs/run.sh --scenario clean_intercept --duration 30 --seed 7"

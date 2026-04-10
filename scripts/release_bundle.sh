#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT_DIR"

release_dir="${1:-build/release}"

./scripts/product_check.sh

gradle_ok=0
if ./gradlew --no-daemon clean distZip; then
  gradle_ok=1
else
  echo "[warn] gradlew distZip failed; building offline fallback bundle with local javac/jar." >&2
fi

mkdir -p "$release_dir"

if [[ "$gradle_ok" -eq 1 ]]; then
  if compgen -G "build/distributions/*.zip" >/dev/null; then
    cp build/distributions/*.zip "$release_dir/"
  fi
else
  mkdir -p build/classes/main
  find src/main/java -name '*.java' | sort > /tmp/airbattle_release_sources.txt
  javac -d build/classes/main @/tmp/airbattle_release_sources.txt

  stage_dir="build/release/offline_stage"
  rm -rf "$stage_dir"
  mkdir -p "$stage_dir/bin" "$stage_dir/lib"

  jar --create --file "$stage_dir/lib/airbattle.jar" --main-class airbattle.Main -C build/classes/main .

  cp -R configs "$stage_dir/configs"
  cp -R assets "$stage_dir/assets"
  cp -R docs "$stage_dir/docs"
  cp -R scripts "$stage_dir/scripts"
  cp README.md LICENSE "$stage_dir/"
  find "$stage_dir" -name '.DS_Store' -delete

  cat > "$stage_dir/bin/run.sh" <<'EOF'
#!/usr/bin/env bash
set -euo pipefail
ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
exec java -cp "$ROOT_DIR/lib/airbattle.jar" airbattle.Main "$@"
EOF
  chmod +x "$stage_dir/bin/run.sh"

  jar --create --file "$release_dir/airbattle-offline-bundle.zip" -C "$stage_dir" .
fi

if [[ -d "build/reports/product" ]]; then
  rm -rf "$release_dir/reports"
  mkdir -p "$release_dir/reports"
  cp -R build/reports/product/. "$release_dir/reports/"
fi

echo "[ok] Release bundle staged at: $release_dir"

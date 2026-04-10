#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT_DIR"

errors=0

report_error() {
  echo "[error] $1" >&2
  errors=1
}

check_model_visibility_and_imports() {
  local file line base
  for file in src/main/java/airbattle/model/*.java; do
    base="$(basename "$file")"

    if grep -Eq '^[[:space:]]*public[[:space:]]+(final[[:space:]]+)?(class|interface|enum|record)[[:space:]]+' "$file"; then
      if [[ "$base" != "SimulationRunner.java" ]]; then
        report_error "$file exposes a public type. Keep model internals package-private."
      fi
    fi

    while IFS= read -r line; do
      case "$line" in
        import\ airbattle.*)
          if [[ "$line" != "import airbattle.Config;" \
             && "$line" != "import airbattle.Math3D;" \
             && "$line" != "import airbattle.Math3D.Vec3;" ]]; then
            report_error "$file imports forbidden dependency: $line"
          fi
          ;;
        import\ static\ airbattle.*)
          if [[ "$line" != import\ static\ airbattle.Math3D.* ]]; then
            report_error "$file imports forbidden static dependency: $line"
          fi
          ;;
      esac
    done < <(sed -n 's/^[[:space:]]*//; /^import /p' "$file")
  done
}

check_outer_package_dependencies() {
  local file line base
  for file in src/main/java/airbattle/*.java; do
    base="$(basename "$file")"
    while IFS= read -r line; do
      case "$line" in
        import\ airbattle.model.*)
          if [[ "$line" != "import airbattle.model.SimulationRunner;" ]]; then
            report_error "$file imports internal model type: $line"
          fi
          ;;
      esac
    done < <(sed -n 's/^[[:space:]]*//; /^import /p' "$file")
  done
}

check_model_visibility_and_imports
check_outer_package_dependencies

if [[ "$errors" -ne 0 ]]; then
  exit 1
fi

echo "[ok] Architecture boundaries are valid."

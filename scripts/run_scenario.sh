#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT_DIR"

log_has_network_error() {
  local log_file="$1"
  if command -v rg >/dev/null 2>&1; then
    rg -q "UnknownHostException|services.gradle.org|Could not resolve host" "$log_file"
  else
    grep -Eq "UnknownHostException|services.gradle.org|Could not resolve host" "$log_file"
  fi
}

if [[ "${AIRBATTLE_FORCE_LOCAL_JAVA:-0}" != "1" && -x "./gradlew" ]]; then
  gradle_log="$(mktemp "/tmp/airbattle_gradle_run.$$".XXXXXX.log)"
  if ./gradlew --no-daemon run --args="$*" >"$gradle_log" 2>&1; then
    cat "$gradle_log"
    rm -f "$gradle_log"
    exit 0
  fi
  if log_has_network_error "$gradle_log"; then
    echo "[warn] gradlew run unavailable in current network; falling back to local javac/java path." >&2
  else
    echo "[warn] gradlew run failed; falling back to local javac/java path." >&2
    echo "[warn] gradle log saved at: $gradle_log" >&2
  fi
  rm -f "$gradle_log"
fi

mkdir -p build/classes/main
find src/main/java -name '*.java' | sort > /tmp/airbattle_main_sources.txt
javac -d build/classes/main @/tmp/airbattle_main_sources.txt

java -cp build/classes/main airbattle.Main "$@"

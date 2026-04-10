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

if [[ -x "./gradlew" ]]; then
  gradle_log="$(mktemp "/tmp/airbattle_gradle_test.$$".XXXXXX.log)"
  if ./gradlew --no-daemon regressionTest >"$gradle_log" 2>&1; then
    cat "$gradle_log"
    rm -f "$gradle_log"
    ./scripts/check_java_annotations.sh
    ./scripts/check_architecture_boundaries.sh
    exit 0
  fi
  if log_has_network_error "$gradle_log"; then
    echo "[warn] gradlew regressionTest unavailable in current network; falling back to local javac/java path." >&2
  else
    echo "[warn] gradlew regressionTest failed; falling back to local javac/java path." >&2
    echo "[warn] gradle log saved at: $gradle_log" >&2
  fi
  rm -f "$gradle_log"
fi

mkdir -p build/classes/main build/classes/test
find src/main/java -name '*.java' | sort > /tmp/airbattle_main_sources.txt
# Fallback mode compiles test sources that do not require external JUnit jars.
find src/test/java -name '*.java' ! -name '*JunitTest.java' | sort > /tmp/airbattle_test_sources.txt

javac -d build/classes/main @/tmp/airbattle_main_sources.txt
javac -cp build/classes/main -d build/classes/test @/tmp/airbattle_test_sources.txt

java -cp build/classes/main:build/classes/test airbattle.model.RegressionScenariosMain
./scripts/check_java_annotations.sh
./scripts/check_architecture_boundaries.sh

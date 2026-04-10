#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT_DIR"

DOC_FILE="docs/FOCUS_TREE_STATUS.md"
if [[ ! -f "$DOC_FILE" ]]; then
  echo "[error] missing $DOC_FILE" >&2
  exit 1
fi

tmp_all="$(mktemp /tmp/airbattle_java_all.XXXXXX.txt)"
tmp_doc="$(mktemp /tmp/airbattle_java_doc.XXXXXX.txt)"
tmp_missing="$(mktemp /tmp/airbattle_java_missing.XXXXXX.txt)"
tmp_extra="$(mktemp /tmp/airbattle_java_extra.XXXXXX.txt)"
cleanup() {
  rm -f "$tmp_all" "$tmp_doc" "$tmp_missing" "$tmp_extra"
}
trap cleanup EXIT

if command -v rg >/dev/null 2>&1; then
  rg --files -g '*.java' | sort > "$tmp_all"
  rg -o "src/(main|test)/java/airbattle(/[A-Za-z0-9_]+)+\\.java" "$DOC_FILE" | sort -u > "$tmp_doc" || true
else
  find src -name '*.java' | sed 's#^\./##' | sort > "$tmp_all"
  grep -Eo "src/(main|test)/java/airbattle(/[A-Za-z0-9_]+)+\\.java" "$DOC_FILE" | sort -u > "$tmp_doc" || true
fi

comm -23 "$tmp_all" "$tmp_doc" > "$tmp_missing"
comm -13 "$tmp_all" "$tmp_doc" > "$tmp_extra"

if [[ -s "$tmp_missing" || -s "$tmp_extra" ]]; then
  echo "[error] Java annotation mismatch in $DOC_FILE" >&2
  if [[ -s "$tmp_missing" ]]; then
    echo "[error] missing entries:" >&2
    cat "$tmp_missing" >&2
  fi
  if [[ -s "$tmp_extra" ]]; then
    echo "[error] stale entries (not found in code):" >&2
    cat "$tmp_extra" >&2
  fi
  exit 1
fi

echo "[ok] Java annotation coverage is complete."

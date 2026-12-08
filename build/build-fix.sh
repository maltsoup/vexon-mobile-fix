#!/usr/bin/env bash
set -euo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ORIG="${1:-}"
OUT="${2:-$HERE/../Vexon-1.0.0-Mobile-Fix.jar}"
EXPECTED="9b641e6c0fb86679e8f24a14cc89f417bd330049c6e44248da0198c406891684"

if [[ -z "$ORIG" ]]; then
  echo "usage: $0 /path/to/Vexon-1.0.0.jar [output.jar]" >&2
  exit 2
fi
if [[ ! -f "$ORIG" ]]; then
  echo "error: input jar not found: $ORIG" >&2
  exit 2
fi

actual="$(sha256sum "$ORIG" | awk '{print $1}')"
if [[ "$actual" != "$EXPECTED" ]]; then
  echo "error: unexpected input jar SHA-256" >&2
  echo "  expected: $EXPECTED" >&2
  echo "  actual:   $actual" >&2
  echo "Use the official Vexon 1.0.0 jar for Minecraft 1.21.11." >&2
  exit 1
fi

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
mkdir -p "$WORK/classes"

ASM_CP="$HERE/lib/asm-9.11.1.jar:$HERE/lib/asm-tree-9.11.1.jar"

javac --release 17 \
  -cp "$ASM_CP" \
  -d "$WORK/classes" \
  "$HERE/PatchVexon.java" \
  "$HERE/HeadlessFontMetrics.java"

java -cp "$WORK/classes:$ASM_CP" \
  PatchVexon "$ORIG" "$OUT"

unzip -t "$OUT" | tail -n 1
echo "built: $OUT"
sha256sum "$OUT"

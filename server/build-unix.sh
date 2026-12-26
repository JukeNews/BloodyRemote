#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

BLOOD="${BLOOD:-$(command -v blood || echo "$HOME/.blood/v0.0.23/bin/blood")}"
if [ ! -x "$BLOOD" ]; then
  echo "Blood compiler not found. Install Blood v0.0.23 or set BLOOD=/path/to/blood" >&2
  exit 1
fi

OS="$(uname -s)"
ARCH="$(uname -m)"
OUT="bloody-remote-$(printf '%s' "$OS" | tr '[:upper:]' '[:lower:]')-${ARCH}"

echo "=== blood check ==="
"$BLOOD" check
echo "=== blood test ==="
"$BLOOD" test
echo "=== blood lint ==="
"$BLOOD" lint
echo "=== blood build ($OUT) ==="
"$BLOOD" build pc_remote.main -o "$OUT"
echo "Built: $(pwd)/$OUT"

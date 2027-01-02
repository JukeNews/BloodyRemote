#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

BLOOD="${BLOOD:-$(command -v blood || echo "$HOME/.blood/v0.0.30/bin/blood")}"
if [ ! -x "$BLOOD" ]; then
  echo "Blood compiler not found. Install Blood v0.0.30 or set BLOOD=/path/to/blood" >&2
  exit 1
fi

export BLOOD_TOOLCHAIN=local
version="$("$BLOOD" --version)"
if [[ ! "$version" =~ ^blood[[:space:]]0\.0\.30([[:space:]]|$) ]]; then
  echo "Expected Blood v0.0.30; got $version" >&2
  exit 1
fi

OS="$(uname -s)"
ARCH="$(uname -m)"
OUT="bloody-remote-$(printf '%s' "$OS" | tr '[:upper:]' '[:lower:]')-${ARCH}"

cargo build --locked --release --manifest-path ../transport/Cargo.toml --target-dir ../transport/target
export LIBRARY_PATH="$PWD/../transport/target/release:${LIBRARY_PATH:-}"
echo "=== blood check ==="
"$BLOOD" check
echo "=== blood test ==="
"$BLOOD" test
echo "=== blood lint ==="
"$BLOOD" lint
echo "=== blood build ($OUT) ==="
"$BLOOD" build pc_remote.main -o "$OUT"
echo "Built: $(pwd)/$OUT"

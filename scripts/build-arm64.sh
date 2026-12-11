#!/usr/bin/env bash
set -euo pipefail

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
export PLATFORMS="${PLATFORMS:-linux/arm64}"
export DOCKERFILE="${DOCKERFILE:-Dockerfile.arm64}"

exec bash "$DIR/build.sh" "$@"

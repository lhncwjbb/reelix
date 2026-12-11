#!/usr/bin/env bash
set -euo pipefail

IMAGE="${IMAGE:-lhncwjbb/reelix}"
VERSION="${VERSION:-1.0.0}"
PLATFORMS="${PLATFORMS:-linux/amd64,linux/arm64}"
PUSH="${PUSH:-0}"
BUILDER="${BUILDER:-reelix-builder}"
DOCKERFILE="${DOCKERFILE:-Dockerfile}"

cd "$(dirname "$0")/.."

if ! docker buildx inspect "$BUILDER" >/dev/null 2>&1; then
  docker buildx create --name "$BUILDER" --driver docker-container >/dev/null
fi
docker buildx use "$BUILDER" >/dev/null

TAGS=(-t "$IMAGE:$VERSION" -t "$IMAGE:latest")
if [[ "$PLATFORMS" != *,* ]]; then
  case "$PLATFORMS" in
    *arm64*) TAGS+=(-t "$IMAGE:$VERSION-arm64") ;;
    *amd64*) TAGS+=(-t "$IMAGE:$VERSION-amd64") ;;
  esac
fi

ARGS=(--platform "$PLATFORMS" -f "$DOCKERFILE" "${TAGS[@]}")

if [ "$PUSH" = "1" ]; then
  ARGS+=(--push)
elif [[ "$PLATFORMS" == *,* ]]; then
  mkdir -p dist
  ARGS+=(--output "type=oci,dest=dist/reelix-${VERSION}.tar")
else
  ARGS+=(--load)
fi

docker buildx build "${ARGS[@]}" .
echo "done: $IMAGE:$VERSION [$PLATFORMS] via $DOCKERFILE"

#!/usr/bin/env bash
# Builds rc-cards/catalog with the Livery CLI, signs its manifest and uploads it to this
# repository's `rc-cards` release, where the app's GitHubReleaseSource reads it.
#
#   LIVERY_KEY_FILE=heron.key LIVERY_KEY_ID=heron scripts/rc-cards/publish-catalog.sh
#
# The manifest expires 14 days after it is built (rc-cards/catalog/catalog.json), so this runs
# again at least that often: .github/workflows/rc-cards.yml does it weekly.
set -euo pipefail

: "${LIVERY_KEY_FILE:?the private key from livery keygen}"
: "${LIVERY_KEY_ID:?the key id the app trusts}"
LIVERY_VERSION="${LIVERY_VERSION:-0.29.0}"
REPO="${GITHUB_REPOSITORY:-yschimke/heron}"
TAG="rc-cards"

root="$(cd "$(dirname "$0")/../.." && pwd)"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

curl -fsSL -o "$work/livery.zip" \
  "https://github.com/yschimke/livery/releases/download/v${LIVERY_VERSION}/livery-${LIVERY_VERSION}.zip"
unzip -q "$work/livery.zip" -d "$work"
livery="$work/livery-${LIVERY_VERSION}/bin/livery"

"$livery" build "$root/rc-cards/catalog" "$work/out" \
  --key "$LIVERY_KEY_FILE" --key-id "$LIVERY_KEY_ID" \
  --github "$REPO" --tag "$TAG" --inspect

# A prerelease, so the app's own releases stay "latest".
if ! gh release view "$TAG" -R "$REPO" >/dev/null 2>&1; then
  gh release create "$TAG" -R "$REPO" --prerelease --latest=false \
    --title "Remote Compose card templates" \
    --notes "The signed Livery catalog the timeline plays cards from. Published by scripts/rc-cards/publish-catalog.sh."
fi
# Templates are named by their hash, so older manifests' templates stay downloadable.
gh release upload "$TAG" -R "$REPO" "$work"/out/* --clobber

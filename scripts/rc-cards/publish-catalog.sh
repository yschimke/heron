#!/usr/bin/env bash
# Captures Heron's card designs and builds the catalog (`:rc-cards:cardCatalog`, rc-cards/catalog
# with the captured designs), builds it with the Livery CLI, signs its manifest and uploads it to
# this repository's `rc-cards` release, where the app's GitHubReleaseSource reads it.
#
#   scripts/rc-cards/publish-catalog.sh                                     # development key
#   LIVERY_KEY_FILE=heron.key LIVERY_KEY_ID=heron scripts/rc-cards/publish-catalog.sh
#
# Without LIVERY_KEY_FILE it signs with Livery's published development key, which the app trusts
# for now (RcCardCatalog). Anyone can sign with that key, so move to a key of the fork's own
# before a build goes to real users.
#
# The manifest expires 14 days after it is built (rc-cards/catalog/catalog.json), so this runs
# again at least that often: .github/workflows/rc-cards.yml does it weekly.
set -euo pipefail

# Livery's development key pair, published on purpose (DevelopmentSigningKey in livery-publish;
# `livery build --dev-key` from the release after 0.29.0). Not a secret.
DEV_KEY_ID="livery-development"
DEV_KEY="MC4CAQAwBQYDK2VwBCIEIKl0N8T/B6ERBEVbfyJsUeVTBr3JWWyzfHyAkOzYJamE"
LIVERY_VERSION="${LIVERY_VERSION:-0.29.0}"
REPO="${GITHUB_REPOSITORY:-yschimke/heron}"
TAG="rc-cards"

root="$(cd "$(dirname "$0")/../.." && pwd)"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

if [ -z "${LIVERY_KEY_FILE:-}" ]; then
  echo "signing with Livery's development key" >&2
  LIVERY_KEY_FILE="$work/development.key"
  printf '%s\n' "$DEV_KEY" > "$LIVERY_KEY_FILE"
  LIVERY_KEY_ID="$DEV_KEY_ID"
fi
: "${LIVERY_KEY_ID:?the key id the app trusts, with LIVERY_KEY_FILE}"

curl -fsSL -o "$work/livery.zip" \
  "https://github.com/yschimke/livery/releases/download/v${LIVERY_VERSION}/livery-${LIVERY_VERSION}.zip"
unzip -q "$work/livery.zip" -d "$work"
livery="$work/livery-${LIVERY_VERSION}/bin/livery"

(cd "$root" && ./gradlew --quiet :rc-cards:cardCatalog)

"$livery" build "$root/rc-cards/build/catalog" "$work/out" \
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

# Card templates

The Livery catalog the timeline plays Remote Compose cards from. `catalog/` is a `livery build`
source tree; `designs/poll-card` is Livery 0.29.0's sample poll for `social/poll@1`.

It is published, signed, as assets of this repository's `rc-cards` release by
[`scripts/rc-cards/publish-catalog.sh`](../scripts/rc-cards/publish-catalog.sh), from
[`.github/workflows/rc-cards.yml`](../.github/workflows/rc-cards.yml) on `main` and weekly. The
app trusts the key set in `RcCardCatalog`, Livery's development key for now (`ui/timeline/.../rccard/RcCards.kt`).

## Keys

For now the catalog is signed with Livery's published **development key** (`livery-development`),
and `RcCardCatalog` trusts it: `scripts/rc-cards/publish-catalog.sh` with no arguments signs with it.
Anyone can sign with that key, so a build that trusts it trusts any catalog. Move to a key of the
fork's own before a build goes to real users:

1. `livery keygen heron` writes `heron.key` (private) and `heron.pub`. Keep `heron.key` out of
   every repository.
2. Add `heron.key`'s contents as the `LIVERY_SIGNING_KEY` repository secret, and `heron` as the
   `LIVERY_KEY_ID` repository variable. The workflow then signs with it.
3. Set `KeyId` and `PublicKey` (the contents of `heron.pub`) in `RcCardCatalog`.

To publish by hand: `scripts/rc-cards/publish-catalog.sh`, or with your own key
`LIVERY_KEY_FILE=heron.key LIVERY_KEY_ID=heron scripts/rc-cards/publish-catalog.sh`.

## Trying a template

On desktop, an unsigned catalog skips the key: build one with
`livery build rc-cards/catalog /tmp/catalog`, serve it (`python3 -m http.server -d /tmp/catalog 8765`)
and run with `HERON_RC_CATALOG=http://127.0.0.1:8765/`.

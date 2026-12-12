# Card templates

The Livery catalog the timeline draws Remote Compose cards from: Heron's own cards, and the cards
posts carry.

| Contract | Design | Draws |
| --- | --- | --- |
| `heron/link@1` | `link-card` | a plain link's preview (not GIFs, blurred previews or the media presentations) |
| `heron/record@1` | `record-card` | an embedded feed, list, starter pack or labeler |
| `heron/quote@1` | `quote-card` | a quoted post with only plain text; quotes with media, embeds, links, mentions or hashtags stay native |
| `social/poll@1` | `poll-card` | a poll a post carries (Livery 0.29.0's sample, committed as built) |

`catalog/` is the hand-written source: `catalog.json`, the contracts, and each design's
`design.json`. Heron's designs are Kotlin, in
[`src/test/kotlin/.../HeronCardDesigns.kt`](src/test/kotlin/com/tunjid/heron/rccards/HeronCardDesigns.kt),
written with Livery's `livery-capture-cmp`. `./gradlew :rc-cards:cardCatalog` captures them against
their contracts and lays them over `catalog/` as `build/catalog`; their `.rc` files are build
output, never committed. A design that reads a value its contract doesn't declare fails
`./gradlew :rc-cards:test`.

In the app, `StandardCardSlot` draws each card from the catalog, and falls back to Heron's own
composable while the catalog has no template for it, where cards can't play (iOS for now), or when
its data doesn't bind. Taps go to the card frame around them, as before, except for the quote's
author line: `heron/quote@1` minor 1 adds a `profile` action that opens the author's profile. A
quote template that doesn't emit it never plays, so the quote draws natively, with its own profile
tap, until the catalog's design has it.

It is published, signed, as assets of this repository's `rc-cards` release by
[`scripts/rc-cards/publish-catalog.sh`](../scripts/rc-cards/publish-catalog.sh), from
[`.github/workflows/rc-cards.yml`](../.github/workflows/rc-cards.yml) on `main` and weekly. The
app trusts the key set in `RcCardCatalog`, Livery's development key for now (`ui/timeline/.../rccard/RcCards.kt`).

## Projections

`catalog/projections/` holds [Livery projections](https://livery.coo.ee/projections.html): CEL
that turns a record of a collection Heron has no code for into one of the contracts above, so a
catalog update can draw a new kind of linked record without an app release. `whtwnd-blog-entry`
draws WhiteWind blog posts as `heron/record@1`. Each projection's `examples` must project and bind:
`./gradlew :rc-cards:test` checks them, and `livery build` refuses the catalog otherwise.

In the app, `ProjectedLinkedRecordCardRenderer` is the timeline's `LocalLinkedRecordCardRenderer`.
It is a fallback, never an override: only records Heron can't type reach it, and one with no
projection, a guard that doesn't hold, or a dataset that doesn't bind draws Heron's native
linked-record card. The record's value is the projection's `value`; its `context` is the record's
`uri`, `collection`, the post's `link`, its `author` (`did`, `handle`, `displayName`, `avatar`)
and `facts`, the same facts design selection sees.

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
`./gradlew :rc-cards:cardCatalog && livery build rc-cards/build/catalog /tmp/catalog`, serve it (`python3 -m http.server -d /tmp/catalog 8765`)
and run with `HERON_RC_CATALOG=http://127.0.0.1:8765/`.

## Live cards

A post whose link card is a card page (`https://rc.schimke.ee/p/<actor>/c/<rkey>`) draws the
`ee.schimke.rc.card` record it names, once fetched (`RcRecordCardSlot`). The record's data plays in
this catalog's template for its contract, like a card inside a post. While the record has `live`,
Heron instead plays the stream it names with rc-players' `RcStreamPlayer`
(`ui/timeline/.../rccard/RcLiveCard.kt`), over the stream's HTTP long-poll binding:

- `GET <live.url>/next?stream=<live.stream>&held=<hash>` returns the frames of each version the card
  doesn't hold yet;
- `POST <live.url>/up` carries its taps.

The author's server composes the card, so a tap or a change on the server recomposes it, and the
card can change its layout as well as its values. Until the first version arrives, the template
card shows.

android-simulator's `samples/mocked-backend` runs one: a live poll whose card recomposes as people
vote and turns into its results when the poll closes, recorded against a MockServer stand-in for
Bluesky.

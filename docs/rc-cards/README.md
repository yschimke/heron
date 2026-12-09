# Remote Compose cards in Heron

An experiment on this fork: posts that carry a **card**, an interactive piece of UI such as a poll,
a score or a check-in, drawn by a [Remote Compose](https://github.com/yschimke/rc-players) player
in Heron's timeline. Cards are server-driven UI: their templates are published, signed and updated
through [Livery](https://github.com/yschimke/livery), without an app release.

## The shape of it

- **A card is data inside the post.** An ordinary `app.bsky.feed.post` carries the card under an
  extra `"ee.schimke.rc.card"` key, as an `ee.schimke.rc.defs#payload`
  ([lexicon](lexicons/ee/schimke/rc/defs.json)). The payload names a Livery contract
  (`social/poll@1`), the data for it, and plain `text` for every client that can't draw it. It
  carries no UI. Heron reads it with the post, so drawing a card needs no second fetch.
- **A card that changes is its own record.** Posts are effectively immutable on Bluesky: an edited
  post isn't reliably re-indexed, and editing changes the reference that replies and likes point
  at. So a card that changes after posting, such as a live draft, is an `ee.schimke.rc.card` record
  ([lexicon](lexicons/ee/schimke/rc/card.json)) in the author's repository. The post links to it
  through its link card.
- **The UI is a signed template.** Heron trusts one or more Livery catalogs, each signed with
  Ed25519 by a key built into the app. A card draws only in a template from a trusted catalog that
  is eligible for the contract. A post can never bring its own document to run.
- **Answers are records too.** A vote is an `ee.schimke.rc.action`
  ([lexicon](lexicons/ee/schimke/rc/action.json)) in the voter's own repository, naming the post
  (or card record) and one of its contract's actions.

## What other clients see

Clients ignore fields they don't know, so the Bluesky app and every other client see an ordinary
post: its text and its link card.

- **The thumbnail is a snapshot of the card.** Posting a card renders it once with the RC player and
  uses the PNG as the link card's thumbnail, so a poll still looks like a poll, just not a live one.
- **The text stands alone.** "Lunch? 🌮 or 🍜" works without the card, and it is what search,
  moderation and screen readers read.
- **The link opens the card page**, which can draw the card with the Wasm player. Voting there
  needs an AT Protocol login on the page; without it, other clients can look but not vote.
- **The card never replaces the `embed`.** A custom embed type would leave other clients with
  nothing but the text.

## Why Livery

Livery already does the parts that make server-driven UI safe to ship:

| Need | Livery |
|---|---|
| Templates no one can tamper with | Manifests signed with Ed25519, a per-publisher key that can be limited to contract prefixes, and content-addressed blobs checked by size and SHA-256 (PROTOCOL.md §1, §3) |
| Safe updates | `serial` with rollback protection, expiry with a grace period, `revoked` designs, and contract `major`/`minor` evolution where a minor may only add optional inputs (§3.3, §4.3) |
| Data, not documents, in the record | Contracts with typed inputs, lists and actions. Data binds through `ContractBinder`, which refuses rather than drops (§4.1) |
| Only the interactions a card is allowed | Actions are named in the contract and dropped if undeclared. `open-url` follows an allowlist, and risky features (shaders, sound, embedded images) are off unless the app opts in (§3.5, §7) |
| A poll already | The sample catalog's `social/poll@1` contract and `poll-card` design: a question, up to four options with share, result and mark, and an `app:vote` action |
| A timeline that doesn't jump | `LiverySlot` draws complete on its first frame from memory, holds a placeholder to the template's last height, and `LiveryPrepareAhead` prepares the cards ahead of a scroll |

It also fits Heron as it is. Livery 0.29.0 builds with the same Kotlin (2.5.0), Compose
Multiplatform (1.13.0), AGP (9.5.3), Ktor (3.6.2) and compileSdk (37.1), and on the same rc-player
(4.7.0) step 1 uses.

**Updating a design changes every card that uses it.** A card names a contract, not a document,
so a new catalog release with a better `poll-card` redraws every poll in every timeline at the next
refresh. Not one record is rewritten. A card that must never change names an exact `sha256`, and it
plays that template or only its text.

## How Heron plays a card

1. **Read.** An inline card arrives with the post, on `Post.Record.rcCard`. A card record is linked
   from the post's link card, `https://rc.schimke.ee/p/<actor>/c/<rkey>`. Heron resolves it to
   `at://<actor>/ee.schimke.rc.card/<rkey>` and stores it beside the post, as it stores an atmo.rsvp
   event, as an `RcCard : Record.Embeddable.External`.
2. **Plan.** In `PostExternalEmbed`, `LiverySlot(item = card.uri, data = card.data + tallies)` asks
   Livery's planner for the contract's template, binds the data, and draws it. If nothing plays
   (an unknown contract, data that doesn't bind, no trusted template), the card's `text` shows in
   the slot's `fallback`.
3. **Act.** The card emits `vote` with `option`. Heron's action handler for `app:vote` enqueues an
   `ee.schimke.rc.action` write on the `WriteQueue`, so the vote is offline-first like every other
   write. It also updates the card's own data at once (`mark: "✓"`), and the slot redraws in place.
4. **Refresh.** Tallies are data: the count of action records naming the card. New tallies change
   the slot's `data`, and `LiverySlot` updates the card in place with no placeholder in between.

The counts need someone who reads every vote. There are two choices, and neither needs a document
stream:

- a **backlink index** that already reads the network (Constellation counts records linking to a
  record), queried per card; or
- a small **card host**: an AppView for `ee.schimke.rc.*` that reads Jetstream and answers
  `getCard(uri)` with the record and its tallies. This one can also close polls and check that each
  account votes once.

## Where RC streams still fit

A card is a template plus data, so polls, scores and check-ins never need a document stream. The
streams and changesets in rc-players
([RC_STREAM.md](https://github.com/yschimke/rc-players/blob/main/docs/design/RC_STREAM.md)) are
for documents that are not a template: a **live draft**, the composer's own UI as the author
writes it, or an **AI reply** composed as a model writes it. These are the cards that need their
own record: its `live` field names the stream while it lasts. When it ends, the card is fixed data
again.

Measured on a four-option poll card, written with keyed rows on rc-players' creation stack:

- **Template + changeset.** A card was a 116–159 B changeset against an 861 B template.
- **Edits.** An edit was 29–37 B.
- **Live votes.** Each vote that came back down the stream as a changeset was 29 B.

Livery's data binding is simpler still for cards, so the post carries data, and changesets stay
for live documents. The measuring test is on rc-players' `agent/festive-babbage-10bvah` branch
(`RcAtprotoCardTest`).

## Step 1: a document drawn in a post

Done on this branch, in `ui/timeline` only. A post whose link card points at an https URL ending
in `.rc` draws that document with `rc-player-compose` in place of the link preview:

- The card keeps the document's aspect ratio.
- The link preview shows while it loads and if it can't be read.
- Fetched bytes and prepared documents are cached.

Two fixtures, fetched from GitHub and drawn by Heron's `RcCard` on the desktop JVM:

![A 640×480 title card drawn in a post](images/titlecard.png)
![A wrap-content tile drawn in a post](images/tile.png)

**This step plays any document from any URL, unsigned.** That is fine to check that the player fits
a timeline, and not fine to ship. Step 2 replaces it with Livery's gate, after which only signed
templates play.

## What two people need to use it together

**Accounts.** Each person needs an AT Protocol account (a Bluesky account is one). Nothing else is
needed to log in: Heron also accepts app passwords, which matters below.

**The app.** A build of this fork for each person:

| Platform | What it takes |
|---|---|
| Android | The easiest. CI's `build-android-app` makes an APK. Give the fork its own `applicationId` (for example `ee.schimke.heron`), so it installs beside Heron from Play. Share the APK directly or through Firebase App Distribution. |
| Desktop | `./gradlew :desktopApp:run`, or a packaged DMG. An unsigned macOS DMG needs right-click → Open. |
| iOS | An Apple Developer account, a bundle id and TestFlight. Heron's CI already has the signing steps; they need the fork's own certificates and profile. |

**Login.** Heron's OAuth client is `https://heron.social/oauth-client-metadata.json`, with its
callback on heron.social. That link opens Heron's own app id, not a fork with another one. Until the
fork has its own client metadata and callback (a page on a domain we control, plus the Android App
Links and iOS associated-domains files), log in with an **app password**.

**Heron's services.** The fork keeps calling Heron's `social.heron.*` endpoints on heron.social
(feeds, publications, events, push registration). That works for an experiment. Push notifications
are tied to Heron's app id and won't reach a fork.

**For cards:**

- **A signed catalog**, published as GitHub releases: `livery keygen`, then `livery build … --github`.
  Its public key is built into the fork.
- **A way to post a card.** Until the composer can make one, a short script writes the post with
  its card and a snapshot thumbnail.
- **The card page** on `rc.schimke.ee`: the link card other clients show. A static page is enough
  to start. Card records also need `/p/<actor>/c/<rkey>`, the link Heron resolves.
- **Tallies**, from a backlink index or the card host above. Without either, each person sees only
  their own vote.

With those, person A posts a poll, person B sees it as a card in their timeline and votes, and both
see the tallies change.

## Order of work

1. ~~**A document in a post.**~~ Done on this branch.
2. **Cards in the data layer**, in its own PR as Heron's CONTRIBUTING asks: #3. It reads inline
   cards with the post, and card records through their link.
3. **Livery in the timeline**: #4. `RcCardSlot` plays an inline card through `LiverySlot`,
   themed from the Material colour scheme, with the link card as its fallback. Votes are marked
   locally for now. On desktop, `HERON_RC_CATALOG=<url>` loads an unsigned development catalog
   (`livery build <catalog> <out>`, served over HTTP). Signed releases turn on once the catalog's
   public key is set in `RcCardCatalog.trustedKey`. iOS shows the link card until Livery has an
   iOS Ed25519 verifier.
4. **Votes and tallies.** `app:vote` to `ee.schimke.rc.action` through the `WriteQueue`, with
   tallies from a backlink index first.
5. **Posting a card** from the composer, starting with a poll.
6. **Live drafts** over an RC stream, once the rest works.

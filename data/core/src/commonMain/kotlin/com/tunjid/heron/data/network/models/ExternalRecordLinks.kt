/*
 *    Copyright 2024 Adetunji Dahunsi
 *
 *    Licensed under the Apache License, Version 2.0 (the "License");
 *    you may not use this file except in compliance with the License.
 *    You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 *    Unless required by applicable law or agreed to in writing, software
 *    distributed under the License is distributed on an "AS IS" BASIS,
 *    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *    See the License for the specific language governing permissions and
 *    limitations under the License.
 */

package com.tunjid.heron.data.network.models

import app.bsky.feed.Post as BskyPost
import app.bsky.feed.PostView
import app.bsky.richtext.FacetFeatureUnion
import com.tunjid.heron.data.core.models.RcCard
import com.tunjid.heron.data.core.types.EmbeddableRecordUri
import com.tunjid.heron.data.core.types.EventUri
import com.tunjid.heron.data.core.types.LinkedRecordUri
import com.tunjid.heron.data.core.types.ProfileId
import com.tunjid.heron.data.core.types.RcCardUri
import com.tunjid.heron.data.core.types.UnknownRecordUri
import com.tunjid.heron.data.core.types.Uri
import com.tunjid.heron.data.core.types.asLinkedRecordUriOrNull
import com.tunjid.heron.data.core.types.asRecordUriOrNull
import com.tunjid.heron.data.core.types.profileId
import com.tunjid.heron.data.core.types.recordKey
import com.tunjid.heron.data.core.types.requireCollection
import com.tunjid.heron.data.database.entities.PopulatedPostEntity
import com.tunjid.heron.data.database.entities.postembeds.ExternalEmbedEntity
import com.tunjid.heron.data.utilities.safeDecodeAs

/**
 * The record a link card's URL names, when it matches one of [RecordLinkPatterns]. The uri keeps
 * the URL's actor, which may be a handle; [externalRecordUris] checks it against the post.
 */
internal fun String.externalRecordUriOrNull(): EmbeddableRecordUri? {
    val address = removePrefix(Uri.Host.Https.prefix)
        .removePrefix("www.")
        .substringBefore('#')
    val hostAndPath = address.substringBefore('?')
    val query = address.substringAfter('?', missingDelimiterValue = "")
    val host = hostAndPath.substringBefore('/')
    val path = hostAndPath.substringAfter('/', missingDelimiterValue = "")
    return RecordLinkPatterns.firstNotNullOfOrNull { pattern ->
        if (pattern.host != host) null
        else pattern.recordUriOrNull(
            path = path,
            query = query,
        )
    }
}

internal fun PostView.externalRecordUris(): List<EmbeddableRecordUri> =
    listOfNotNull(
        externalAssociatedView()
            ?.external
            ?.uri
            ?.uri
            ?.externalRecordUriOrNull(),
    ).mapNotNull { uri ->
        val profileId = profileIdFromPostOrNull(
            actor = uri.profileId().id,
        ) ?: return@mapNotNull null
        linkableRecordUriOrNull(
            actor = profileId.id,
            collection = uri.requireCollection(),
            recordKey = uri.recordKey.value,
        )
    }

internal fun PopulatedPostEntity.unresolvedExternalRecordLinks(): List<Pair<ExternalEmbedEntity, EmbeddableRecordUri>> {
    if (externalEmbeds.isEmpty()) return emptyList()
    return externalEmbeds.mapNotNull { embed ->
        val recordUri = embed.uri.uri.externalRecordUriOrNull() ?: return@mapNotNull null
        val isResolved = associatedExternalRecords.any { it.recordUri.isSameRecordAs(recordUri) }
        if (isResolved) null else embed to recordUri
    }
}

internal fun EmbeddableRecordUri.isSameRecordAs(
    other: EmbeddableRecordUri,
) = requireCollection() == other.requireCollection() && recordKey == other.recordKey

/**
 * A page that shows one record, on [host].
 */
internal sealed interface RecordLinkPattern {
    val host: String

    fun recordUriOrNull(
        path: String,
        query: String,
    ): EmbeddableRecordUri?

    /**
     * A page that names a record in [collection] by its path, and optionally its query: [path] is
     * `/`-separated segments, each a literal, `{actor}` (a DID, or a handle the post must vouch
     * for), `{rkey}`, `{tid}` (a record key that is a TID) or `{*}` (any one segment). After a
     * `?`, `name={rkey}` or `name={tid}` reads the record key from a query parameter.
     */
    data class Path(
        override val host: String,
        val path: String,
        val collection: String,
    ) : RecordLinkPattern {
        private val segments = path.substringBefore('?').split('/')
        private val queryParameters = path.substringAfter('?', missingDelimiterValue = "")
            .queryParameters()

        override fun recordUriOrNull(
            path: String,
            query: String,
        ): EmbeddableRecordUri? {
            val pathSegments = path.removeSuffix("/").split('/')
            if (pathSegments.size != segments.size) return null
            val urlQueryParameters = query.queryParameters()
            var actor: String? = null
            var recordKey: String? = null
            fun capture(
                placeholder: String,
                value: String,
            ): Boolean {
                when (placeholder) {
                    ActorSegment -> actor = value
                    RecordKeySegment -> recordKey = value
                    TidSegment -> if (value.isTid()) recordKey = value else return false
                    AnySegment -> if (value.isEmpty()) return false
                    else -> return placeholder == value
                }
                return true
            }
            segments.forEachIndexed { index, segment ->
                val captured = capture(
                    placeholder = segment,
                    value = pathSegments[index],
                )
                if (!captured) return null
            }
            queryParameters.forEach { (name, placeholder) ->
                val captured = capture(
                    placeholder = placeholder,
                    value = urlQueryParameters[name] ?: return null,
                )
                if (!captured) return null
            }
            return linkableRecordUriOrNull(
                actor = actor ?: return null,
                collection = collection,
                recordKey = recordKey ?: return null,
            )
        }
    }

    /**
     * A record browser whose path is the record's own at-uri:
     * `<host>/at://<actor>/<collection>/<rkey>`. The record can be in any collection.
     */
    data class AtUriPath(
        override val host: String,
    ) : RecordLinkPattern {
        override fun recordUriOrNull(
            path: String,
            query: String,
        ): EmbeddableRecordUri? {
            val decoded = path
                .replace("%3A", ":", ignoreCase = true)
                .replace("%2F", "/", ignoreCase = true)
            val atUri = when {
                decoded.startsWith(Uri.Host.AtProto.prefix) -> decoded.removePrefix(Uri.Host.AtProto.prefix)
                // Some links collapse the uri's double slash.
                decoded.startsWith("at:/") -> decoded.removePrefix("at:/")
                else -> return null
            }
            val segments = atUri.removeSuffix("/").split('/')
            if (segments.size != 3) return null
            return linkableRecordUriOrNull(
                actor = segments[0],
                collection = segments[1],
                recordKey = segments[2],
            )
        }
    }
}

/**
 * Link pages Heron resolves to the record they show. Add a page here to have its links resolve;
 * the collection decides how the record is stored and drawn, and a collection without a dedicated
 * type is kept as a [LinkedRecordUri].
 */
internal val RecordLinkPatterns: List<RecordLinkPattern> = listOf(
    // atmo.rsvp event pages.
    RecordLinkPattern.Path(
        host = "atmo.rsvp",
        path = "p/$ActorSegment/e/$RecordKeySegment",
        collection = EventUri.NAMESPACE,
    ),
    // Smoke Signal event pages.
    RecordLinkPattern.Path(
        host = "smokesignal.events",
        path = "$ActorSegment/$RecordKeySegment",
        collection = EventUri.NAMESPACE,
    ),
    // Blacksky event pages.
    RecordLinkPattern.Path(
        host = "blacksky.community",
        path = "event/$ActorSegment/$RecordKeySegment",
        collection = EventUri.NAMESPACE,
    ),
    // Card pages: the link other clients show for an ee.schimke.rc.card record.
    RecordLinkPattern.Path(
        host = RcCard.PAGE_HOST,
        path = "p/$ActorSegment/c/$RecordKeySegment",
        collection = RcCardUri.NAMESPACE,
    ),
    // WhiteWind blog entries: /<actor>/<rkey>, optionally pinned to a cid, and the
    // /<actor>/entries/<title>?rkey=<rkey> links its entry lists share.
    RecordLinkPattern.Path(
        host = "whtwnd.com",
        path = "$ActorSegment/$TidSegment",
        collection = WhiteWindEntryCollection,
    ),
    RecordLinkPattern.Path(
        host = "whtwnd.com",
        path = "$ActorSegment/$TidSegment/$AnySegment",
        collection = WhiteWindEntryCollection,
    ),
    RecordLinkPattern.Path(
        host = "whtwnd.com",
        path = "$ActorSegment/entries/$AnySegment?rkey=$TidSegment",
        collection = WhiteWindEntryCollection,
    ),
    // PDSls, a record browser.
    RecordLinkPattern.AtUriPath(
        host = "pdsls.dev",
    ),
)

/**
 * The record at `at://<actor>/<collection>/<recordKey>`, typed, when it's one Heron resolves from
 * a link card: an event, a card, or a record in a collection without a dedicated type. Other
 * collections Heron knows, like posts, are embedded by Bluesky itself, so links to them stay
 * links.
 */
private fun linkableRecordUriOrNull(
    actor: String,
    collection: String,
    recordKey: String,
): EmbeddableRecordUri? {
    // Actors are either DIDs or handles, which always contain a dot. This rules out
    // app routes that share the url shape of a record link.
    if (!actor.startsWith("did:") && '.' !in actor) return null
    if (recordKey.isEmpty()) return null
    return when (val uri = "${Uri.Host.AtProto.prefix}$actor/$collection/$recordKey".asRecordUriOrNull()) {
        is EventUri,
        is RcCardUri,
        -> uri as EmbeddableRecordUri
        is UnknownRecordUri -> uri.uri.asLinkedRecordUriOrNull()
        else -> null
    }
}

private fun String.queryParameters(): Map<String, String> =
    split('&')
        .filter { '=' in it }
        .associate { it.substringBefore('=') to it.substringAfter('=') }

/** Whether this is a TID: 13 characters of base32-sortable, the record key most records use. */
private fun String.isTid(): Boolean =
    length == 13 &&
        first() in TidFirstCharacters &&
        all { it in TidCharacters }

private fun PostView.profileIdFromPostOrNull(
    actor: String,
): ProfileId? {
    if (
        actor.matchesProfile(
            did = author.did.did,
            handle = author.handle.handle,
        )
    ) return ProfileId(author.did.did)

    quotedPostProfileView()?.let { quotedAuthor ->
        if (
            actor.matchesProfile(
                did = quotedAuthor.did.did,
                handle = quotedAuthor.handle.handle,
            )
        ) return ProfileId(quotedAuthor.did.did)
    }
    val bskyPost = record.safeDecodeAs<BskyPost>() ?: return null
    val textBytes = bskyPost.text.encodeToByteArray()
    return bskyPost.facets
        ?.firstNotNullOfOrNull { facet ->
            val mention = facet.features
                .firstNotNullOfOrNull { it as? FacetFeatureUnion.Mention }
                ?: return@firstNotNullOfOrNull null
            val start = facet.index.byteStart.toInt()
            val end = facet.index.byteEnd.toInt()
            if (start !in 0..end || end > textBytes.size) return@firstNotNullOfOrNull null
            val handle = textBytes.decodeToString(
                startIndex = start,
                endIndex = end,
            ).removePrefix("@")
            mention.value.did.did.takeIf { did ->
                actor.matchesProfile(did = did, handle = handle)
            }
        }
        ?.let(::ProfileId)
}

private fun String.matchesProfile(
    did: String,
    handle: String,
) = this == did || equals(handle, ignoreCase = true)

private const val ActorSegment = "{actor}"
private const val RecordKeySegment = "{rkey}"
private const val TidSegment = "{tid}"
private const val AnySegment = "{*}"

private const val TidCharacters = "234567abcdefghijklmnopqrstuvwxyz"
private const val TidFirstCharacters = "234567abcdefghij"

// The lexicon is at github.com/whtwnd/whitewind-blog, lexicons/com/whtwnd/blog/entry.json.
private const val WhiteWindEntryCollection = "com.whtwnd.blog.entry"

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
import com.tunjid.heron.data.core.types.ProfileId
import com.tunjid.heron.data.core.types.RcCardUri
import com.tunjid.heron.data.core.types.Uri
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
    val host = hostAndPath.substringBefore('/')
    val path = hostAndPath.substringAfter('/', missingDelimiterValue = "")
    return RecordLinkPatterns.firstNotNullOfOrNull { pattern ->
        if (pattern.host != host) null
        else pattern.recordUriOrNull(path = path)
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
 * A page that names one record by its path: [path] is `/`-separated segments, each a literal,
 * `{actor}` (a DID, or a handle the post must vouch for) or `{rkey}`.
 */
internal data class RecordLinkPattern(
    val host: String,
    val path: String,
    val collection: String,
) {
    private val segments = path.split('/')

    fun recordUriOrNull(
        path: String,
    ): EmbeddableRecordUri? {
        val pathSegments = path.removeSuffix("/").split('/')
        if (pathSegments.size != segments.size) return null
        var actor: String? = null
        var recordKey: String? = null
        segments.forEachIndexed { index, segment ->
            val value = pathSegments[index]
            when (segment) {
                ActorSegment -> actor = value
                RecordKeySegment -> recordKey = value
                else -> if (segment != value) return null
            }
        }
        return linkableRecordUriOrNull(
            actor = actor ?: return null,
            collection = collection,
            recordKey = recordKey ?: return null,
        )
    }
}

/**
 * Link pages Heron resolves to the record they show. Add a page here to have its links resolve;
 * the collection decides how the record is stored and drawn.
 */
internal val RecordLinkPatterns = listOf(
    // atmo.rsvp event pages.
    RecordLinkPattern(
        host = "atmo.rsvp",
        path = "p/$ActorSegment/e/$RecordKeySegment",
        collection = EventUri.NAMESPACE,
    ),
    // Smoke Signal event pages.
    RecordLinkPattern(
        host = "smokesignal.events",
        path = "$ActorSegment/$RecordKeySegment",
        collection = EventUri.NAMESPACE,
    ),
    // Blacksky event pages.
    RecordLinkPattern(
        host = "blacksky.community",
        path = "event/$ActorSegment/$RecordKeySegment",
        collection = EventUri.NAMESPACE,
    ),
    // Card pages: the link other clients show for an ee.schimke.rc.card record.
    RecordLinkPattern(
        host = RcCard.PAGE_HOST,
        path = "p/$ActorSegment/c/$RecordKeySegment",
        collection = RcCardUri.NAMESPACE,
    ),
)

/**
 * The record at `at://<actor>/<collection>/<recordKey>`, typed, when it's one Heron resolves from
 * a link card.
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
        else -> null
    }
}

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

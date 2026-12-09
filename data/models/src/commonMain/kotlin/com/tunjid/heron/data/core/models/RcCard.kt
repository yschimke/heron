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

package com.tunjid.heron.data.core.models

import com.tunjid.heron.data.core.types.EmbeddableRecordUri
import com.tunjid.heron.data.core.types.GenericUri
import com.tunjid.heron.data.core.types.ProfileId
import com.tunjid.heron.data.core.types.RcCardId
import com.tunjid.heron.data.core.types.RcCardUri
import com.tunjid.heron.data.core.types.RecordKey
import kotlin.time.Instant
import kotlinx.serialization.Serializable

/**
 * An `ee.schimke.rc.card` record: a card that changes after posting, such as a live draft. A card
 * that never changes travels inside its post instead, as a [Payload] on [Post.Record.rcCard].
 *
 * A record is read from a post's link card. Until it is resolved it is a stub with an empty
 * [contract] and [data], and the link card's title as its [text].
 */
@Serializable
data class RcCard(
    val uri: RcCardUri,
    val cid: RcCardId?,
    val author: Profile,
    /** The Livery contract the [data] is for, as `id@major`, for example `social/poll@1`. */
    val contract: String,
    /** The card's dataset, as JSON text. */
    val data: String,
    /** A design the author asks for, when the reader's catalog has it. */
    val design: String?,
    /** An exact template, as lowercase hex SHA-256. */
    val sha256: String?,
    /** Present while the card is a live Remote Compose stream. */
    val live: Live?,
    /** Plain text for readers without the template. */
    val text: String,
    val createdAt: Instant,
    val sortedAt: Instant,
) : Record.Embeddable.External {
    override val reference: Record.Reference =
        Record.Reference(
            id = cid,
            uri = uri,
        )

    override val embeddableRecordUri: EmbeddableRecordUri = uri

    /** Whether the record has been fetched, rather than stubbed from a link card. */
    val isResolved: Boolean
        get() = cid != null

    /**
     * A card carried inside its post, under the post record's [POST_KEY] key: data for a Livery
     * contract, drawn by a signed Remote Compose template the reader's app already trusts.
     */
    @Serializable
    data class Payload(
        /** The Livery contract the [data] is for, as `id@major`, for example `social/poll@1`. */
        val contract: String,
        /** The card's dataset, as JSON text. */
        val data: String,
        /** A design the author asks for, when the reader's catalog has it. */
        val design: String? = null,
        /** An exact template, as lowercase hex SHA-256. */
        val sha256: String? = null,
        /** Plain text for readers without the template. */
        val text: String,
    )

    @Serializable
    data class Live(
        val url: GenericUri,
        val stream: String,
    )

    companion object {
        fun uri(
            authorId: ProfileId,
            recordKey: RecordKey,
        ): RcCardUri = RcCardUri(
            uri = "at://${authorId.id}/${RcCardUri.NAMESPACE}/${recordKey.value}",
        )

        /**
         * The host of card pages: the link card a post carries, which other clients show and
         * Heron resolves back to the card.
         */
        const val PAGE_HOST = "rc.schimke.ee"

        /** The key of a [Payload] in an `app.bsky.feed.post` record. */
        const val POST_KEY = "ee.schimke.rc.card"

        fun pageLink(
            authorId: ProfileId,
            recordKey: RecordKey,
        ): GenericUri = GenericUri(
            uri = "https://$PAGE_HOST/p/${authorId.id}/c/${recordKey.value}",
        )
    }
}

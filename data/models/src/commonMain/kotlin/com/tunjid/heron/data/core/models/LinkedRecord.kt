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
import com.tunjid.heron.data.core.types.LinkedRecordId
import com.tunjid.heron.data.core.types.LinkedRecordUri
import kotlin.time.Instant
import kotlinx.serialization.Serializable

/**
 * A record a post links to, in a collection Heron has no dedicated type for. Heron keeps its raw
 * [value] so the record can still be drawn: natively from common field names, or by a card
 * template chosen for its collection.
 *
 * A record is first a stub, from a link card's `associatedRefs` or a link card URL that names it,
 * with a null [cid] and [value]. Fetching it fills both, except that a record whose value is too
 * large to keep has a [cid] and no [value].
 */
@Serializable
data class LinkedRecord(
    val uri: LinkedRecordUri,
    val cid: LinkedRecordId?,
    val author: Profile,
    /** The record's collection NSID, for example `com.whtwnd.blog.entry`. */
    val collection: String,
    /** The record's value as JSON text, or null when it hasn't been fetched or was too large. */
    val value: String?,
    /** When the record was fetched, or null for a stub. */
    val fetchedAt: Instant?,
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

    companion object {
        /**
         * The largest record value kept, in bytes of JSON. Larger records keep only their cid and
         * draw as their link card.
         */
        const val MAX_VALUE_BYTES = 64 * 1024
    }
}

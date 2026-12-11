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

package com.tunjid.heron.data.utilities.multipleEntitysaver

import com.tunjid.heron.data.core.models.LinkedRecord
import com.tunjid.heron.data.core.types.LinkedRecordId
import com.tunjid.heron.data.core.types.LinkedRecordUri
import com.tunjid.heron.data.core.types.profileId
import com.tunjid.heron.data.database.entities.LinkedRecordEntity
import com.tunjid.heron.data.network.models.stubProfileEntity
import kotlin.time.Instant

/**
 * Saves a fetched linked record, replacing any stub written from a link card.
 */
internal fun MultipleEntitySaver.add(
    linkedRecordUri: LinkedRecordUri,
    linkedRecordCid: LinkedRecordId,
    value: String,
    fetchedAt: Instant,
) {
    add(stubProfileEntity(profileId = linkedRecordUri.profileId()))
    add(
        linkedRecordEntity(
            linkedRecordUri = linkedRecordUri,
            linkedRecordCid = linkedRecordCid,
            value = value,
            fetchedAt = fetchedAt,
        ),
    )
}

/**
 * A fetched record. Its [value], JSON text, is kept only up to [LinkedRecord.MAX_VALUE_BYTES]: a
 * larger record keeps its cid, so it isn't fetched again, and draws as its link card.
 */
internal fun linkedRecordEntity(
    linkedRecordUri: LinkedRecordUri,
    linkedRecordCid: LinkedRecordId,
    value: String,
    fetchedAt: Instant,
) = LinkedRecordEntity(
    uri = linkedRecordUri,
    cid = linkedRecordCid,
    authorId = linkedRecordUri.profileId(),
    collection = linkedRecordUri.collection,
    value = value.takeIf { it.encodeToByteArray().size <= LinkedRecord.MAX_VALUE_BYTES },
    fetchedAt = fetchedAt,
)

/**
 * A record known only from a post's link card. Its null cid routes it through `insertOrIgnore`, so
 * it never replaces a fetched record.
 */
internal fun stubLinkedRecordEntity(
    linkedRecordUri: LinkedRecordUri,
) = LinkedRecordEntity(
    uri = linkedRecordUri,
    cid = null,
    authorId = linkedRecordUri.profileId(),
    collection = linkedRecordUri.collection,
    value = null,
    fetchedAt = null,
)

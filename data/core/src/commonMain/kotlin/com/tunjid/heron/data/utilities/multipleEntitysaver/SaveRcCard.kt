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

import com.tunjid.heron.data.core.types.GenericUri
import com.tunjid.heron.data.core.types.RcCardId
import com.tunjid.heron.data.core.types.RcCardUri
import com.tunjid.heron.data.core.types.profileId
import com.tunjid.heron.data.core.types.recordKey
import com.tunjid.heron.data.database.entities.RcCardEntity
import com.tunjid.heron.data.network.BlueskyJson
import com.tunjid.heron.data.network.models.stubProfileEntity
import com.tunjid.heron.data.utilities.tidInstant
import ee.schimke.rc.Card as LexiconRcCard
import kotlin.time.Instant
import sh.christian.ozone.api.model.JsonContent

/**
 * Saves a fetched `ee.schimke.rc.card` record, replacing any stub written from a link card.
 */
internal fun MultipleEntitySaver.add(
    rcCardUri: RcCardUri,
    rcCardCid: RcCardId,
    card: LexiconRcCard,
) {
    val profileId = rcCardUri.profileId()
    add(stubProfileEntity(profileId = profileId))
    add(
        RcCardEntity(
            uri = rcCardUri,
            cid = rcCardCid,
            authorId = profileId,
            contract = card.contract,
            data = BlueskyJson.encodeToString(JsonContent.serializer(), card.data),
            design = card.design,
            sha256 = card.sha256,
            liveUrl = card.live?.url?.uri?.let(::GenericUri),
            liveStream = card.live?.stream,
            text = card.text,
            createdAt = card.createdAt,
            sortedAt = card.createdAt,
        ),
    )
}

/**
 * A card known only from a post's link card. Its null cid routes it through `insertOrIgnore`, so
 * it never replaces a fetched card.
 */
internal fun stubRcCardEntity(
    rcCardUri: RcCardUri,
    text: String,
): RcCardEntity {
    val createdAt = rcCardUri.recordKey.tidInstant ?: Instant.DISTANT_PAST
    return RcCardEntity(
        uri = rcCardUri,
        cid = null,
        authorId = rcCardUri.profileId(),
        contract = "",
        data = EmptyData,
        design = null,
        sha256 = null,
        liveUrl = null,
        liveStream = null,
        text = text,
        createdAt = createdAt,
        sortedAt = createdAt,
    )
}

private const val EmptyData = "{}"

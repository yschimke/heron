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

package com.tunjid.heron.data.database.entities

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.tunjid.heron.data.core.models.RcCard
import com.tunjid.heron.data.core.types.EmbeddableRecordUri
import com.tunjid.heron.data.core.types.GenericUri
import com.tunjid.heron.data.core.types.ProfileId
import com.tunjid.heron.data.core.types.RcCardId
import com.tunjid.heron.data.core.types.RcCardUri
import kotlin.time.Instant

/**
 * An `ee.schimke.rc.card` record. A row with a null [cid] is a stub written from a post's link
 * card, and is replaced when the record is fetched.
 */
@Entity(
    tableName = "rcCards",
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["did"],
            childColumns = ["authorId"],
            onDelete = ForeignKey.CASCADE,
            onUpdate = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["uri"]),
        Index(value = ["authorId"]),
        Index(value = ["sortedAt"]),
    ],
)
data class RcCardEntity(
    @PrimaryKey
    val uri: RcCardUri,
    val cid: RcCardId?,
    val authorId: ProfileId,
    val contract: String,
    val data: String,
    val design: String?,
    val sha256: String?,
    val liveUrl: GenericUri?,
    val liveStream: String?,
    val text: String,
    val createdAt: Instant,
    val sortedAt: Instant,
)

data class PopulatedRcCardEntity(
    @Embedded
    val entity: RcCardEntity,
    @Embedded(prefix = "author_")
    val author: ProfileEntity,
) : PopulatedRecordEntity {
    override val recordUri: EmbeddableRecordUri
        get() = entity.uri
}

fun PopulatedRcCardEntity.asExternalModel() = RcCard(
    uri = entity.uri,
    cid = entity.cid,
    author = author.asExternalModel(),
    contract = entity.contract,
    data = entity.data,
    design = entity.design,
    sha256 = entity.sha256,
    live = entity.liveUrl?.let { url ->
        entity.liveStream?.let { stream ->
            RcCard.Live(
                url = url,
                stream = stream,
            )
        }
    },
    text = entity.text,
    createdAt = entity.createdAt,
    sortedAt = entity.sortedAt,
)

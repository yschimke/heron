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

import com.tunjid.heron.data.core.models.ModelSerializerFormat
import com.tunjid.heron.data.core.models.ModelUrlSafeBase64
import com.tunjid.heron.data.core.models.Post
import com.tunjid.heron.data.core.models.RcCard
import com.tunjid.heron.data.core.models.fromBase64EncodedUrl
import com.tunjid.heron.data.database.entities.asExternalModel
import com.tunjid.heron.data.network.BlueskyJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import sh.christian.ozone.api.model.JsonContent

class RcCardPayloadTest {

    @Test
    fun postWithCard_keepsTheCardOnItsRecord() {
        val record = postRecord(
            card = """
                {
                    "contract": "social/poll@1",
                    "data": $PollData,
                    "design": "poll-compact",
                    "text": "Lunch? Tacos / Ramen"
                }
            """,
        )
            .asPostEntityRecordData()
            ?.asExternalModel()

        assertNotNull(record)
        assertEquals("Lunch? 🌮 or 🍜", record.text)
        val card = assertNotNull(record.rcCard)
        assertEquals("social/poll@1", card.contract)
        assertEquals("poll-compact", card.design)
        assertNull(card.sha256)
        assertEquals("Lunch? Tacos / Ramen", card.text)
        assertEquals(Json.parseToJsonElement(PollData), Json.parseToJsonElement(card.data))
    }

    @Test
    fun postWithoutCard_hasNone() {
        val record = postRecord(card = null)
            .asPostEntityRecordData()
            ?.asExternalModel()

        assertNotNull(record)
        assertNull(record.rcCard)
    }

    @Test
    fun malformedCard_isDroppedButThePostIsKept() {
        listOf(
            // Missing its contract
            """{ "data": {}, "text": "A card" }""",
            // Not an object
            """ "social/poll@1" """,
            // A contract over its 128 byte limit
            """{ "contract": "${"x".repeat(129)}", "data": {}, "text": "A card" }""",
        ).forEach { card ->
            val record = postRecord(card = card)
                .asPostEntityRecordData()
                ?.asExternalModel()

            assertNotNull(record, card)
            assertEquals("Lunch? 🌮 or 🍜", record.text, card)
            assertNull(record.rcCard, card)
        }
    }

    @Test
    fun recordsSavedBeforeCards_stillDecode() {
        val saved = ModelUrlSafeBase64.encode(
            ModelSerializerFormat.encodeToByteArray(
                OldPostRecord.serializer(),
                OldPostRecord(
                    text = "Old",
                    createdAt = Instant.parse("2026-01-01T00:00:00Z"),
                ),
            ),
        )

        val record = saved.fromBase64EncodedUrl<Post.Record>()

        assertEquals("Old", record.text)
        assertNull(record.rcCard)
    }
}

/** The shape of [Post.Record] stored before it had a card. */
@Serializable
private data class OldPostRecord(
    val text: String,
    val createdAt: Instant,
)

private const val PollData = """{"question":"Lunch?","options":["Tacos","Ramen"]}"""

private fun postRecord(
    card: String?,
): JsonContent = BlueskyJson.decodeFromString(
    """
    {
        "${'$'}type": "app.bsky.feed.post",
        "text": "Lunch? 🌮 or 🍜",
        "createdAt": "2026-12-09T10:00:00Z"
        ${card?.let { ""","${RcCard.POST_KEY}": $it""" }.orEmpty()}
    }
    """,
)

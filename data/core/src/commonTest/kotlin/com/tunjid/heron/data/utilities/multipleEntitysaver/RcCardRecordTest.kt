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

import com.tunjid.heron.data.core.types.ProfileId
import com.tunjid.heron.data.core.types.RcCardUri
import com.tunjid.heron.data.network.BlueskyJson
import ee.schimke.rc.Card as LexiconRcCard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import sh.christian.ozone.api.model.JsonContent

class RcCardRecordTest {

    @Test
    fun cardRecord_decodesWithItsDataAndLiveStream() {
        val card = BlueskyJson.decodeFromString<LexiconRcCard>(PollCardJson)

        assertEquals("social/poll@1", card.contract)
        assertEquals("Lunch? Tacos / Ramen", card.text)
        assertEquals("https://cards.example/stream", card.live?.url?.uri)
        assertEquals("42", card.live?.stream)
        assertEquals(
            Json.parseToJsonElement(PollData),
            Json.parseToJsonElement(
                BlueskyJson.encodeToString(JsonContent.serializer(), card.data),
            ),
        )
    }

    @Test
    fun cardRecord_withoutOptionalFields_decodes() {
        val card = BlueskyJson.decodeFromString<LexiconRcCard>(
            """
            {
                "${'$'}type": "ee.schimke.rc.card",
                "contract": "social/poll@1",
                "data": {},
                "text": "A poll",
                "createdAt": "2026-12-09T10:00:00Z"
            }
            """,
        )

        assertNull(card.design)
        assertNull(card.sha256)
        assertNull(card.live)
        assertEquals(
            JsonObject(emptyMap()),
            Json.parseToJsonElement(
                BlueskyJson.encodeToString(JsonContent.serializer(), card.data),
            ),
        )
    }

    @Test
    fun stub_isUnresolvedAndCarriesTheLinkCardTitle() {
        val uri = RcCardUri("at://did:plc:author/ee.schimke.rc.card/3mzcard2k7x2a")
        val stub = stubRcCardEntity(
            rcCardUri = uri,
            text = "Lunch?",
        )

        assertNull(stub.cid)
        assertEquals(ProfileId("did:plc:author"), stub.authorId)
        assertEquals("Lunch?", stub.text)
        assertEquals("", stub.contract)
        assertEquals("{}", stub.data)
        assertEquals(stub.createdAt, stub.sortedAt)
    }
}

private const val PollData = """{"question":"Lunch?","options":["Tacos","Ramen"]}"""

private val PollCardJson = """
{
    "${'$'}type": "ee.schimke.rc.card",
    "contract": "social/poll@1",
    "data": $PollData,
    "design": "poll-compact",
    "live": { "url": "https://cards.example/stream", "stream": "42" },
    "text": "Lunch? Tacos / Ramen",
    "createdAt": "2026-12-09T10:00:00Z"
}
"""

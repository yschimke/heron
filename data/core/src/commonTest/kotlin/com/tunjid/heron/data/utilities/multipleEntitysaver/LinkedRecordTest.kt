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

import app.bsky.embed.ExternalViewExternal
import com.tunjid.heron.data.core.models.LinkedRecord
import com.tunjid.heron.data.core.types.LinkedRecordId
import com.tunjid.heron.data.core.types.LinkedRecordUri
import com.tunjid.heron.data.core.types.ProfileId
import com.tunjid.heron.data.core.types.StandardDocumentUri
import com.tunjid.heron.data.network.BlueskyJson
import com.tunjid.heron.data.network.models.associatedLinkedRecordRefs
import com.tunjid.heron.data.network.models.associatedStandardRefs
import com.tunjid.heron.data.network.models.withoutStrongRefs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.serialization.json.Json
import sh.christian.ozone.api.model.JsonContent

class LinkedRecordTest {

    @Test
    fun associatedRefs_inUnknownCollections_areLinkedRecords() {
        val external = externalView(
            EntryUri to "bafyentry",
            DocumentUri to "bafydocument",
            "at://did:plc:author/app.bsky.feed.post/3post" to "bafypost",
            "at://did:plc:author/community.lexicon.calendar.event/3event" to "bafyevent",
            "at://did:plc:author/not-an-nsid/3lbmvzjtqh52b" to "bafybad",
        )

        assertEquals(
            listOf(
                LinkedRecordUri(
                    uri = EntryUri,
                ) to LinkedRecordId(
                    id = "bafyentry",
                ),
            ),
            external.associatedLinkedRecordRefs(),
        )
    }

    @Test
    fun associatedRefs_inKnownCollections_keepTheirTypes() {
        val external = externalView(
            EntryUri to "bafyentry",
            DocumentUri to "bafydocument",
        )

        assertEquals(
            StandardDocumentUri(
                uri = DocumentUri,
            ),
            external.associatedStandardRefs()?.documentUri,
        )
    }

    @Test
    fun associatedRefs_withoutRefs_areEmpty() {
        assertEquals(emptyList(), externalView().associatedLinkedRecordRefs())
    }

    @Test
    fun urlRecords_namedByAStrongRef_areDropped() {
        // Saved again from the URL with no cid, the record would replace the row with its cid.
        val external = externalView(EntryUri to "bafyentry")
        val fromUrl = listOf(
            LinkedRecordUri(
                uri = EntryUri,
            ),
            LinkedRecordUri(
                uri = OtherEntryUri,
            ),
        )
        assertEquals(
            listOf(
                LinkedRecordUri(
                    uri = OtherEntryUri,
                ),
            ),
            external.withoutStrongRefs(
                recordUris = fromUrl,
            ),
        )
    }

    @Test
    fun urlRecords_withoutRefs_areKept() {
        val fromUrl = listOf(
            LinkedRecordUri(
                uri = EntryUri,
            ),
        )
        assertEquals(
            fromUrl,
            externalView().withoutStrongRefs(
                recordUris = fromUrl,
            ),
        )
    }

    @Test
    fun fetchedRecord_keepsItsValue() {
        val value = BlueskyJson.encodeToString(
            serializer = JsonContent.serializer(),
            value = BlueskyJson.decodeFromString<JsonContent>(
                string = EntryValue,
            ),
        )
        val entity = linkedRecordEntity(
            linkedRecordUri = LinkedRecordUri(
                uri = EntryUri,
            ),
            linkedRecordCid = LinkedRecordId(
                id = "bafyentry",
            ),
            value = value,
            fetchedAt = FetchedAt,
        )

        assertEquals(
            LinkedRecordId(
                id = "bafyentry",
            ),
            entity.cid,
        )
        assertEquals(
            ProfileId(
                id = "did:plc:author",
            ),
            entity.authorId,
        )
        assertEquals("com.whtwnd.blog.entry", entity.collection)
        assertEquals(FetchedAt, entity.fetchedAt)
        assertEquals(
            Json.parseToJsonElement(
                string = EntryValue,
            ),
            Json.parseToJsonElement(
                string = requireNotNull(entity.value),
            ),
        )
    }

    @Test
    fun oversizedRecord_keepsItsCidButNotItsValue() {
        val content = "x".repeat(LinkedRecord.MAX_VALUE_BYTES)
        val entity = linkedRecordEntity(
            linkedRecordUri = LinkedRecordUri(
                uri = EntryUri,
            ),
            linkedRecordCid = LinkedRecordId(
                id = "bafyentry",
            ),
            value = """{"content":"$content"}""",
            fetchedAt = FetchedAt,
        )

        assertEquals(
            LinkedRecordId(
                id = "bafyentry",
            ),
            entity.cid,
        )
        assertNull(entity.value)
    }

    @Test
    fun recordAtTheLimit_isKept() {
        val value = """{"content":"${"x".repeat(LinkedRecord.MAX_VALUE_BYTES - 14)}"}"""
        assertEquals(LinkedRecord.MAX_VALUE_BYTES, value.encodeToByteArray().size)
        val entity = linkedRecordEntity(
            linkedRecordUri = LinkedRecordUri(
                uri = EntryUri,
            ),
            linkedRecordCid = LinkedRecordId(
                id = "bafyentry",
            ),
            value = value,
            fetchedAt = FetchedAt,
        )

        assertEquals(value, entity.value)
    }

    @Test
    fun stub_isUnresolvedAndHasNoValue() {
        val stub = stubLinkedRecordEntity(
            linkedRecordUri = LinkedRecordUri(
                uri = EntryUri,
            ),
        )

        assertNull(stub.cid)
        assertNull(stub.value)
        assertNull(stub.fetchedAt)
        assertEquals(
            ProfileId(
                id = "did:plc:author",
            ),
            stub.authorId,
        )
        assertEquals("com.whtwnd.blog.entry", stub.collection)
    }
}

private fun externalView(
    vararg refs: Pair<String, String>,
): ExternalViewExternal = BlueskyJson.decodeFromString(
    """
    {
        "uri": "https://whtwnd.com/bjoernsta.de/3lbmvzjtqh52b",
        "title": "Hello",
        "description": "",
        "associatedRefs": [
            ${refs.joinToString { (uri, cid) -> """{ "uri": "$uri", "cid": "$cid" }""" }}
        ]
    }
    """,
)

private const val EntryUri = "at://did:plc:author/com.whtwnd.blog.entry/3lbmvzjtqh52b"

private const val OtherEntryUri = "at://did:plc:author/com.whtwnd.blog.entry/3other"

private const val DocumentUri = "at://did:plc:author/site.standard.document/3doc"

private val FetchedAt = Instant.fromEpochMilliseconds(
    epochMilliseconds = 1_765_000_000_000,
)

private const val EntryValue = """
{
    "${'$'}type": "com.whtwnd.blog.entry",
    "title": "Hello",
    "content": "# Hello\n\nWorld",
    "visibility": "public",
    "createdAt": "2026-12-09T10:00:00Z"
}
"""

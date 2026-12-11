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

package com.tunjid.heron.timeline.ui.post.linkedrecord

import com.tunjid.heron.data.core.models.LinkedRecord
import com.tunjid.heron.data.core.models.stubProfile
import com.tunjid.heron.data.core.types.GenericUri
import com.tunjid.heron.data.core.types.LinkedRecordId
import com.tunjid.heron.data.core.types.LinkedRecordUri
import com.tunjid.heron.data.core.types.ProfileHandle
import com.tunjid.heron.data.core.types.ProfileId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class LinkedRecordsTest {

    @Test
    fun summary_picksTheFirstTitleFieldAndADescription() {
        assertEquals(
            LinkedRecordSummary(
                source = "whtwnd.com",
                title = "Hello world",
                description = "A first entry",
            ),
            LinkedRecords.summary(
                record = record(
                    value = """{ "name": "ignored", "title": "Hello world", "summary": "A first entry" }""",
                ),
            ),
        )
    }

    @Test
    fun summary_fallsBackThroughTitleFieldsAndSkipsNonStrings() {
        val summary = LinkedRecords.summary(
            record = record(
                value = """{ "title": 4, "name": " ", "displayName": "Ada", "description": { "a": 1 }, "content": "Line one\n\n  line two" }""",
            ),
        )
        assertEquals("Ada", summary?.title)
        assertEquals("Line one line two", summary?.description)
    }

    @Test
    fun summary_doesNotRepeatTextUsedAsTheTitle() {
        val summary = LinkedRecords.summary(
            record = record(
                value = """{ "text": "Only text" }""",
            ),
        )
        assertEquals("Only text", summary?.title)
        assertNull(summary?.description)
    }

    @Test
    fun summary_truncatesLongText() {
        val summary = LinkedRecords.summary(
            record = record(
                value = """{ "title": "${"t".repeat(500)}", "description": "${"d".repeat(500)}" }""",
            ),
        )
        assertEquals(LinkedRecords.MAX_TITLE_LENGTH, summary?.title?.length)
        assertEquals('…', summary?.title?.last())
        assertEquals(LinkedRecords.MAX_DESCRIPTION_LENGTH, summary?.description?.length)
    }

    @Test
    fun summary_isNullWithoutATitleOrValue() {
        listOf(
            """{ "description": "No title", "count": 3 }""",
            null,
            """[1, 2]""",
            """{ not json""",
        ).forEach { value ->
            assertNull(
                actual = LinkedRecords.summary(
                    record = record(
                        value = value,
                    ),
                ),
                message = value,
            )
        }
    }

    @Test
    fun facts_describeTheRecordAndItsLink() {
        assertEquals(
            mapOf(
                "record.collection" to "com.whtwnd.blog.entry",
                "record.authority" to "blog.whtwnd.com",
                "record.domain" to "whtwnd.com",
                "record.name" to "entry",
                "record.did" to "did:plc:author",
                "record.rkey" to "3lbmvzjtqh52b",
                "record.type" to "com.whtwnd.blog.entry",
                "record.keys" to "\$type,content,title",
                "link.domain" to "whtwnd.com",
            ),
            LinkedRecords.facts(
                record = record(
                    value = """{ "${'$'}type": "com.whtwnd.blog.entry", "title": "Hi", "content": "Body" }""",
                ),
                link = GenericUri(
                    uri = "https://www.WhtWnd.com/author.bsky.social/3lbmvzjtqh52b?x=1",
                ),
            ),
        )
    }

    @Test
    fun facts_ofAStubHaveNoValueFacts() {
        val facts = LinkedRecords.facts(
            record = record(value = null),
            link = null,
        )
        assertEquals(
            setOf(
                "record.collection",
                "record.authority",
                "record.domain",
                "record.name",
                "record.did",
                "record.rkey",
            ),
            facts.keys,
        )
    }

    @Test
    fun authority_reversesTheNsidAuthority() {
        assertEquals(
            expected = "frontpage.unravel.fyi",
            actual = LinkedRecords.authority(
                collection = "fyi.unravel.frontpage.post",
            ),
        )
        assertEquals(
            expected = "unravel.fyi",
            actual = LinkedRecords.source(
                collection = "fyi.unravel.frontpage.post",
            ),
        )
        assertEquals(
            expected = "example.com",
            actual = LinkedRecords.source(
                collection = "com.example.thing",
            ),
        )
    }
}

private fun record(
    value: String?,
) = LinkedRecord(
    uri = LinkedRecordUri(
        uri = "at://did:plc:author/com.whtwnd.blog.entry/3lbmvzjtqh52b",
    ),
    cid = value?.let {
        LinkedRecordId(
            id = "bafyrecord",
        )
    },
    author = stubProfile(
        did = ProfileId(
            id = "did:plc:author",
        ),
        handle = ProfileHandle(
            id = "author.bsky.social",
        ),
    ),
    collection = "com.whtwnd.blog.entry",
    value = value,
    fetchedAt = value?.let {
        Instant.fromEpochMilliseconds(
            epochMilliseconds = 0,
        )
    },
)

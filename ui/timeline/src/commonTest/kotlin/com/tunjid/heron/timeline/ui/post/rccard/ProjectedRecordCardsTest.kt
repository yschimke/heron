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

package com.tunjid.heron.timeline.ui.post.rccard

import com.tunjid.heron.data.core.models.ExternalEmbed
import com.tunjid.heron.data.core.models.LinkedRecord
import com.tunjid.heron.data.core.models.stubProfile
import com.tunjid.heron.data.core.types.GenericUri
import com.tunjid.heron.data.core.types.ImageUri
import com.tunjid.heron.data.core.types.LinkedRecordId
import com.tunjid.heron.data.core.types.LinkedRecordUri
import com.tunjid.heron.data.core.types.ProfileHandle
import com.tunjid.heron.data.core.types.ProfileId
import ee.schimke.livery.protocol.Contract
import ee.schimke.livery.protocol.Manifest
import ee.schimke.livery.protocol.Projection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

class ProjectedRecordCardsTest {

    @Test
    fun context_carriesTheRecordItsAuthorAndFacts() {
        val context = ProjectedRecordCards.context(
            record = record(),
            link = link(),
            facts = mapOf("record.domain" to "whtwnd.com"),
        )
        assertEquals(
            expected = Json.parseToJsonElement(
                string = """
                {
                  "uri": "at://did:plc:author/com.whtwnd.blog.entry/3lbmvzjtqh52b",
                  "collection": "com.whtwnd.blog.entry",
                  "link": "https://whtwnd.com/author.bsky.social/3lbmvzjtqh52b",
                  "author": {
                    "did": "did:plc:author",
                    "handle": "author.bsky.social",
                    "displayName": "Author",
                    "avatar": "https://cdn.bsky.app/img/avatar/plain/did:plc:author/a@jpeg"
                  },
                  "facts": { "record.domain": "whtwnd.com" }
                }
                """,
            ),
            actual = context,
        )
    }

    @Test
    fun project_aRecordAProjectionAppliesTo_queriesItsContractWithBothFacts() {
        val projected = assertNotNull(
            actual = ProjectedRecordCards.project(
                manifest = manifest(),
                collection = Collection,
                value = value(visibility = "public"),
                context = context(),
                facts = mapOf("record.domain" to "whtwnd.com"),
            ),
        )
        val (query, data) = projected
        assertEquals(
            expected = "heron/record@1",
            actual = query.contract,
        )
        assertEquals(
            expected = RcCards.InApp,
            actual = query.caps,
        )
        assertEquals(
            expected = mapOf(
                "record.domain" to "whtwnd.com",
                "record.kind" to "blog",
            ),
            actual = query.facts,
        )
        assertEquals(
            expected = JsonPrimitive("Writing a CEL interpreter"),
            actual = data["title"],
        )
        assertEquals(
            expected = JsonPrimitive("Blog post by @author.bsky.social"),
            actual = data["subtitle"],
        )
    }

    @Test
    fun project_aRecordItsGuardRejects_isNotProjected() {
        assertNull(
            actual = ProjectedRecordCards.project(
                manifest = manifest(),
                collection = Collection,
                value = value(visibility = "author"),
                context = context(),
                facts = emptyMap(),
            ),
        )
    }

    @Test
    fun project_aCollectionWithoutAProjection_isNotProjected() {
        assertNull(
            actual = ProjectedRecordCards.project(
                manifest = manifest(),
                collection = "fyi.unravel.frontpage.post",
                value = value(visibility = "public"),
                context = context(),
                facts = emptyMap(),
            ),
        )
    }

    @Test
    fun project_aDatasetThatDoesNotBind_isNotProjected() {
        // `title` is required, and the projection leaves it unset.
        val unbound = Projection(
            id = "untitled",
            kind = Collection,
            contract = "heron/record@1",
            inputs = mapOf("subtitle" to "'Blog post'"),
        )
        assertNull(
            actual = ProjectedRecordCards.project(
                manifest = manifest(
                    projection = unbound,
                ),
                collection = Collection,
                value = value(visibility = "public"),
                context = context(),
                facts = emptyMap(),
            ),
        )
    }

    private fun context(): JsonObject = ProjectedRecordCards.context(
        record = record(),
        link = link(),
        facts = emptyMap(),
    )
}

private const val Collection = "com.whtwnd.blog.entry"

private val BlogEntry = Projection(
    id = "whtwnd-blog-entry",
    kind = Collection,
    contract = "heron/record@1",
    `when` = "value.?visibility.orValue('public') == 'public' && has(value.title)",
    inputs = mapOf(
        "title" to "value.title.truncate(120)",
        "subtitle" to "('Blog post by @' + context.author.handle).truncate(120)",
        "description" to "value.?content.orValue('').truncate(300)",
        "hasDescription" to "value.?content.orValue('') != ''",
        "avatar" to "context.author.?avatar",
    ),
    facts = mapOf("record.kind" to "'blog'"),
)

private val RecordContract = Json { ignoreUnknownKeys = true }.decodeFromString(
    deserializer = Contract.serializer(),
    string = """
    {
      "id": "heron/record", "major": 1,
      "inputs": {
        "title": { "type": "string", "required": true, "maxLength": 120 },
        "subtitle": { "type": "string", "maxLength": 120 },
        "description": { "type": "string", "maxLength": 300 },
        "avatar": { "type": "image" },
        "hasDescription": { "type": "bool", "default": false }
      }
    }
    """,
)

private fun manifest(
    projection: Projection = BlogEntry,
) = Manifest(
    catalog = "heron",
    serial = 1,
    generatedAtEpochMs = 0,
    expiresAtEpochMs = Long.MAX_VALUE,
    contracts = listOf(RecordContract),
    projections = listOf(projection),
)

private fun value(
    visibility: String,
): JsonObject = Json.parseToJsonElement(
    string = """
    {
      "${'$'}type": "com.whtwnd.blog.entry",
      "title": "Writing a CEL interpreter",
      "content": "Projections draw records an app has never seen.",
      "visibility": "$visibility"
    }
    """,
).jsonObject

private fun link() = ExternalEmbed(
    uri = GenericUri(
        uri = "https://whtwnd.com/author.bsky.social/3lbmvzjtqh52b",
    ),
    title = "Writing a CEL interpreter",
    description = "",
    thumb = null,
)

private fun record() = LinkedRecord(
    uri = LinkedRecordUri(
        uri = "at://did:plc:author/com.whtwnd.blog.entry/3lbmvzjtqh52b",
    ),
    cid = LinkedRecordId(
        id = "bafyrecord",
    ),
    author = stubProfile(
        did = ProfileId(
            id = "did:plc:author",
        ),
        handle = ProfileHandle(
            id = "author.bsky.social",
        ),
        displayName = "Author",
        avatar = ImageUri(
            uri = "https://cdn.bsky.app/img/avatar/plain/did:plc:author/a@jpeg",
        ),
    ),
    collection = Collection,
    value = null,
    fetchedAt = null,
)

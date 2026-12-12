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
import com.tunjid.heron.data.core.types.GenericUri
import com.tunjid.heron.data.core.types.ImageUri
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive

class StandardCardsTest {

    private val embed = ExternalEmbed(
        uri = GenericUri("https://www.example.com/a/b?c=d"),
        title = "Title",
        description = "Description",
        thumb = ImageUri("https://cdn.bsky.app/img/thumb.jpg"),
    )

    @Test
    fun linkCardNamesItsDomainAndThumbnail() {
        val data = StandardCards.link(embed)
        assertEquals("example.com", data.getValue("domain").jsonPrimitive.content)
        assertEquals("https://cdn.bsky.app/img/thumb.jpg", data.getValue("thumbnail").jsonPrimitive.content)
        assertEquals(JsonPrimitive(true), data["hasThumbnail"])
    }

    @Test
    fun linkCardWithoutAnHttpsThumbnailDrawsTextOnly() {
        val data = StandardCards.link(embed.copy(thumb = ImageUri("http://example.com/t.jpg")))
        assertFalse("thumbnail" in data)
        assertEquals(JsonPrimitive(false), data["hasThumbnail"])
    }

    @Test
    fun textIsCutToTheContractsLimits() {
        val data = StandardCards.link(embed.copy(title = "x".repeat(500)))
        assertEquals(300, data.getValue("title").jsonPrimitive.content.length)
    }

    @Test
    fun recordCardHidesWhatItDoesNotHave() {
        val data = StandardCards.record("Kotlin folks", "List by @alice", description = null, stat = null, avatar = null)
        assertEquals(JsonPrimitive(false), data["hasDescription"])
        assertEquals(JsonPrimitive(false), data["hasStat"])
        assertFalse("avatar" in data)
    }
}

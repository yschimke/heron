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
import com.tunjid.heron.data.core.models.Post
import com.tunjid.heron.data.core.types.ImageUri
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * Heron's own cards as Livery contracts (rc-cards/catalog/contracts): the data each binds, from the
 * models the timeline already draws. Text is cut to the contract's limits, since data over a limit
 * doesn't bind and the card would fall back to its native composable.
 */
internal object StandardCards {
    const val Link = "heron/link@1"
    const val Record = "heron/record@1"
    const val Quote = "heron/quote@1"

    /** The `heron/quote@1` minor Heron implements: 1 added the `profile` action. */
    const val QuoteMinor = 1

    /** `heron/quote@1`'s action that opens the quoted author's profile. */
    const val QuoteProfileAction = "profile"

    fun link(embed: ExternalEmbed): JsonObject = buildJsonObject {
        text("title", embed.title, 300)
        text("description", embed.description, 300)
        text("domain", embed.uri.uri.domain(), 80)
        val thumbnail = embed.thumb.imageOrNull()
        if (thumbnail != null) put("thumbnail", JsonPrimitive(thumbnail))
        put("hasThumbnail", JsonPrimitive(thumbnail != null))
    }

    fun record(
        title: String,
        subtitle: String,
        description: String?,
        stat: String?,
        avatar: ImageUri?,
    ): JsonObject = buildJsonObject {
        text("title", title, 120)
        text("subtitle", subtitle, 120)
        text("description", description.orEmpty(), 300)
        text("stat", stat.orEmpty(), 40)
        put("hasDescription", JsonPrimitive(!description.isNullOrBlank()))
        put("hasStat", JsonPrimitive(!stat.isNullOrBlank()))
        avatar.imageOrNull()?.let { put("avatar", JsonPrimitive(it)) }
    }

    /**
     * A quoted post with only plain text. One with media, a link card, a further quote, or links,
     * mentions or hashtags in its text is drawn by Heron's own composable, whose text keeps those
     * tappable, so this returns null.
     */
    fun quote(
        post: Post,
        time: String,
    ): JsonObject? {
        if (post.embed != null || post.embeddedRecords.isNotEmpty()) return null
        val record = post.record ?: return null
        if (record.links.isNotEmpty()) return null
        return buildJsonObject {
            text("name", post.author.displayName?.takeIf(String::isNotBlank) ?: post.author.handle.id, 64)
            text("handle", "@${post.author.handle.id}", 253)
            text("time", time, 16)
            text("text", record.text, 3000)
            post.author.avatar.imageOrNull()?.let { put("avatar", JsonPrimitive(it)) }
        }
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.text(
        key: String,
        value: String,
        maxLength: Int,
    ) {
        put(key, JsonPrimitive(value.take(maxLength)))
    }

    // Livery fetches only https images, and only from the hosts RcCards allows.
    private fun ImageUri?.imageOrNull(): String? = this?.uri?.takeIf { it.startsWith("https://") }

    private fun String.domain(): String = substringAfter("://")
        .substringBefore('/')
        .substringBefore('?')
        .substringAfterLast('@')
        .removePrefix("www.")
}

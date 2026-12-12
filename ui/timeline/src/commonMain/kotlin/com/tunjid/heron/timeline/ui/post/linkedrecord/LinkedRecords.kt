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
import com.tunjid.heron.data.core.types.GenericUri
import com.tunjid.heron.data.core.types.recordKey
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * What Heron's native card draws for a [LinkedRecord]: where it's from, and its own title and
 * description, read from common field names.
 */
internal data class LinkedRecordSummary(
    val source: String,
    val title: String,
    val description: String?,
)

internal object LinkedRecords {

    /** Fields read for a title, in order. */
    val TitleFields = listOf("title", "name", "displayName", "headline", "text")

    /** Fields read for a description, in order; the one used as the title is skipped. */
    val DescriptionFields = listOf("description", "summary", "subtitle", "content", "text")

    const val MAX_TITLE_LENGTH = 120
    const val MAX_DESCRIPTION_LENGTH = 300

    /** The record's value as a JSON object, or null for a stub, a dropped or a malformed value. */
    fun valueObject(record: LinkedRecord): JsonObject? {
        val value = record.value ?: return null
        return try {
            Json.parseToJsonElement(value).jsonObject
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /**
     * The native card for [record], or null when its value has no usable title, so the post's link
     * card draws instead.
     */
    fun summary(record: LinkedRecord): LinkedRecordSummary? {
        val value = valueObject(
            record = record,
        ) ?: return null
        val (titleField, title) = TitleFields.firstNotNullOfOrNull { field ->
            value.text(
                field = field,
            )?.let { field to it }
        } ?: return null
        val description = DescriptionFields
            .asSequence()
            .filter { it != titleField }
            .firstNotNullOfOrNull { field ->
                value.text(
                    field = field,
                )
            }
        return LinkedRecordSummary(
            source = source(
                collection = record.collection,
            ),
            title = title.truncate(
                maxLength = MAX_TITLE_LENGTH,
            ),
            description = description?.truncate(
                maxLength = MAX_DESCRIPTION_LENGTH,
            ),
        )
    }

    /**
     * Flat facts about [record], for choosing a card template for it. [link] is the link card's URL,
     * when the record came from one.
     *
     * - `record.collection`: the NSID, `com.whtwnd.blog.entry`
     * - `record.authority`: the NSID's authority as a domain, `blog.whtwnd.com`
     * - `record.domain`: the authority's last two labels, `whtwnd.com`
     * - `record.name`: the NSID's name, `entry`
     * - `record.did`, `record.rkey`: the record's repo and key
     * - `record.type`: the value's `$type`, when it's a string
     * - `record.keys`: the value's top level keys, sorted and comma separated
     * - `link.domain`: the link's host, without `www.`
     */
    fun facts(
        record: LinkedRecord,
        link: GenericUri?,
    ): Map<String, String> = buildMap {
        val collection = record.collection
        put("record.collection", collection)
        put(
            "record.authority",
            authority(
                collection = collection,
            ),
        )
        put(
            "record.domain",
            source(
                collection = collection,
            ),
        )
        put("record.name", collection.substringAfterLast('.'))
        put("record.did", record.author.did.id)
        put("record.rkey", record.uri.recordKey.value)
        valueObject(
            record = record,
        )?.let { value ->
            (value["\$type"] as? JsonPrimitive)
                ?.takeIf(JsonPrimitive::isString)
                ?.let { put("record.type", it.content) }
            put("record.keys", value.keys.sorted().joinToString(separator = ","))
        }
        link?.host()?.let { put("link.domain", it) }
    }

    /** The NSID's authority, as the domain it reverses: `fyi.unravel.frontpage.post` is `frontpage.unravel.fyi`. */
    fun authority(collection: String): String =
        collection.split('.')
            .dropLast(1)
            .asReversed()
            .joinToString(separator = ".")

    /** The authority's registrable looking domain: `fyi.unravel.frontpage.post` is `unravel.fyi`. */
    fun source(collection: String): String =
        collection.split('.')
            .dropLast(1)
            .take(2)
            .asReversed()
            .joinToString(separator = ".")

    private fun JsonObject.text(field: String): String? =
        (get(field) as? JsonPrimitive)
            ?.takeIf(JsonPrimitive::isString)
            ?.contentOrNull
            ?.replace(Whitespace, " ")
            ?.trim()
            ?.takeIf(String::isNotEmpty)

    private fun String.truncate(maxLength: Int): String =
        if (length <= maxLength) this
        else take(maxLength - 1).trimEnd() + "…"

    private fun GenericUri.host(): String? = uri
        .substringAfter("://", missingDelimiterValue = "")
        .substringBefore('/')
        .substringBefore('?')
        .substringBefore('#')
        .substringAfterLast('@')
        .substringBefore(':')
        .lowercase()
        .removePrefix("www.")
        .takeIf(String::isNotEmpty)

    private val Whitespace = Regex("\\s+")
}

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

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.tunjid.heron.data.core.models.ExternalEmbed
import com.tunjid.heron.data.core.models.LinkedRecord
import com.tunjid.heron.timeline.ui.post.linkedrecord.LinkedRecordCardRenderer
import com.tunjid.heron.timeline.ui.post.linkedrecord.LinkedRecords
import ee.schimke.livery.client.Bindings
import ee.schimke.livery.client.PlanResult
import ee.schimke.livery.client.TemplateQuery
import ee.schimke.livery.compose.LiverySlot
import ee.schimke.livery.compose.material3.toLiveryTheme
import ee.schimke.livery.projection.ProjectionResult
import ee.schimke.livery.projection.Projector
import ee.schimke.livery.protocol.Manifest
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Draws a linked record of a collection Heron has no code for in a template from the signed
 * catalog, when one of the catalog's projections (Livery's CEL, run by [Projector]) turns the
 * record into a contract's dataset. Every other record draws its fallback, Heron's native card:
 * where cards can't play, while the slot plans, when the record isn't fetched, when the catalog has
 * no projection for its collection or none applies, and when the dataset doesn't bind or no design
 * plays.
 *
 * A projection only ever sees what reaches [LinkedRecordCardRenderer]: Heron's own types and
 * Bluesky's namespaces draw natively before it is asked.
 */
internal object ProjectedLinkedRecordCardRenderer : LinkedRecordCardRenderer {

    @Composable
    override fun Card(
        record: LinkedRecord,
        link: ExternalEmbed,
        facts: Map<String, String>,
        modifier: Modifier,
        fallback: @Composable () -> Unit,
    ) {
        val livery = RcCards.livery ?: return fallback()
        val value = remember(record) {
            LinkedRecords.valueObject(
                record = record,
            )
        } ?: return fallback()
        val context = remember(record, link.uri, facts) {
            ProjectedRecordCards.context(
                record = record,
                link = link,
                facts = facts,
            )
        }
        val theme = MaterialTheme.colorScheme.toLiveryTheme()
        LiverySlot(
            item = record.uri.uri,
            data = ProjectedCardData(
                value = value,
                context = context,
                theme = theme,
            ),
            host = livery.host,
            modifier = modifier,
            fallback = { fallback() },
            slotId = RcCards.SlotId,
        ) {
            ProjectedRecordCards.plan(
                livery = livery,
                collection = record.collection,
                itemId = record.uri.uri,
                value = value,
                context = context,
                facts = facts,
                theme = theme,
            )
        }
    }
}

/** What a projected card draws: a new value, context or colours update it in place. */
private data class ProjectedCardData(
    val value: JsonObject,
    val context: JsonObject,
    val theme: Bindings,
)

internal object ProjectedRecordCards {

    /** One for the app: it caches the catalog's compiled expressions. */
    private val projector = Projector()

    /**
     * What Heron hands a projection beside the record's value, as `context`:
     *
     * - `uri`, `collection`, `link`: the record's AT URI, its collection NSID and the link card's URL
     * - `author`: the record's repo, `{did, handle, displayName?, avatar?}`
     * - `facts`: [LinkedRecords.facts], the same facts design selection sees
     */
    fun context(
        record: LinkedRecord,
        link: ExternalEmbed,
        facts: Map<String, String>,
    ): JsonObject = buildJsonObject {
        put("uri", record.uri.uri)
        put("collection", record.collection)
        put("link", link.uri.uri)
        putJsonObject("author") {
            put("did", record.author.did.id)
            put("handle", record.author.handle.id)
            record.author.displayName
                ?.takeIf(String::isNotBlank)
                ?.let { put("displayName", it) }
            record.author.avatar?.let { put("avatar", it.uri) }
        }
        putJsonObject("facts") {
            facts.forEach { (name, fact) -> put(name, JsonPrimitive(fact)) }
        }
    }

    /**
     * Projects [value], of [collection], with [manifest]'s projections, into the [TemplateQuery]
     * and dataset to plan it with: the projection's contract, Heron's [facts] with the projection's
     * own on top, and the bound dataset. Null when no projection draws it.
     */
    fun project(
        manifest: Manifest,
        collection: String,
        value: JsonObject,
        context: JsonObject,
        facts: Map<String, String>,
    ): Pair<TemplateQuery, JsonObject>? =
        when (
            val result = projector.project(
                manifest = manifest,
                kind = collection,
                value = value,
                context = context,
            )
        ) {
            is ProjectionResult.None -> null
            is ProjectionResult.Ok -> TemplateQuery(
                contract = result.projected.contract.ref,
                caps = RcCards.InApp,
                facts = facts + result.projected.facts,
            ) to result.projected.data
        }

    /**
     * Plans the record's card: the catalog's current manifest projects it, and the planner picks
     * the design for the projection's contract and facts. Falls back when nothing projects it.
     */
    suspend fun plan(
        livery: RcCards.Livery,
        collection: String,
        itemId: String,
        value: JsonObject,
        context: JsonObject,
        facts: Map<String, String>,
        theme: Bindings,
    ): PlanResult = try {
        val manifest = livery.repository.current()
        val projected = manifest?.let {
            project(
                manifest = it,
                collection = collection,
                value = value,
                context = context,
                facts = facts,
            )
        }
        if (projected == null) PlanResult.Fallback("no projection for $collection")
        else livery.planner.forAppData(
            query = projected.first,
            data = projected.second,
            extra = theme,
            decisionId = itemId,
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        PlanResult.Fallback(e.message ?: "unplayable record")
    }
}

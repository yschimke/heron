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

import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tunjid.heron.data.core.models.ExternalEmbed
import com.tunjid.heron.data.core.models.LinkedRecord
import com.tunjid.heron.timeline.ui.post.PostFeatureTextContent
import com.tunjid.heron.timeline.ui.post.rccard.ProjectedLinkedRecordCardRenderer

/**
 * Draws a [LinkedRecord] some other way than Heron's native card, such as from a card template
 * chosen by the record's facts. It's consulted first; it draws [fallback] for a record it doesn't
 * handle, which is Heron's native card, or the link card when the record has nothing to show.
 *
 * It's a fallback, never an override. A post's linked record is drawn, in order, by:
 * 1. Heron's own embed or card, for every collection Heron has a type for and every collection in
 *    Bluesky's own namespaces. Those never become a [LinkedRecord] (see
 *    `asLinkedRecordUriOrNull`), so this renderer never sees them.
 * 2. This renderer, for a record in a collection Heron doesn't know: a catalog's projection, for
 *    example, when one applies to the record's collection.
 * 3. [fallback]: Heron's native linked-record card.
 * 4. The post's link card, when the record has nothing to show.
 */
fun interface LinkedRecordCardRenderer {

    @Composable
    fun Card(
        record: LinkedRecord,
        link: ExternalEmbed,
        facts: Map<String, String>,
        modifier: Modifier,
        fallback: @Composable () -> Unit,
    )

    companion object {
        /** Handles nothing, so every record draws natively. */
        val Native: LinkedRecordCardRenderer = NativeLinkedRecordCardRenderer
    }
}

/**
 * The [LinkedRecordCardRenderer] the timeline consults first: by default the signed catalog's
 * projections, which draw every record they don't apply to natively. Provide
 * [LinkedRecordCardRenderer.Native] to draw every record natively.
 */
val LocalLinkedRecordCardRenderer = staticCompositionLocalOf<LinkedRecordCardRenderer> {
    ProjectedLinkedRecordCardRenderer
}

private object NativeLinkedRecordCardRenderer : LinkedRecordCardRenderer {
    @Composable
    override fun Card(
        record: LinkedRecord,
        link: ExternalEmbed,
        facts: Map<String, String>,
        modifier: Modifier,
        fallback: @Composable () -> Unit,
    ) = fallback()
}

/**
 * A fetched [record] in place of its post's link card: from [LocalLinkedRecordCardRenderer] where
 * it can, else Heron's native card, else [linkCard] when the record has no usable title.
 */
@Composable
internal fun LinkedRecordSlot(
    record: LinkedRecord,
    link: ExternalEmbed,
    modifier: Modifier = Modifier,
    linkCard: @Composable () -> Unit,
) {
    val renderer = LocalLinkedRecordCardRenderer.current
    val facts = remember(record, link.uri) {
        LinkedRecords.facts(
            record = record,
            link = link.uri,
        )
    }
    val summary = remember(record) {
        LinkedRecords.summary(
            record = record,
        )
    }
    renderer.Card(
        record = record,
        link = link,
        facts = facts,
        modifier = modifier,
        fallback = {
            if (summary == null) linkCard()
            else LinkedRecordCard(
                summary = summary,
                link = link,
                modifier = modifier,
            )
        },
    )
}

/** Heron's native card for a linked record: where it's from, its title and description. */
@Composable
private fun LinkedRecordCard(
    summary: LinkedRecordSummary,
    link: ExternalEmbed,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                top = 12.dp,
                start = 16.dp,
                end = 16.dp,
            ),
        verticalArrangement = spacedBy(4.dp),
    ) {
        Text(
            text = summary.source,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.primary,
        )
        PostFeatureTextContent(
            title = summary.title,
            description = summary.description,
            uri = link.uri,
        )
    }
}

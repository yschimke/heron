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

package com.tunjid.heron.rccards

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import ee.schimke.composeai.rccreation.compose.layout.RemoteAlignment
import ee.schimke.composeai.rccreation.compose.layout.RemoteArrangement
import ee.schimke.composeai.rccreation.compose.layout.RemoteColumn
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.layout.RemoteContentScale
import ee.schimke.composeai.rccreation.compose.layout.RemoteImage
import ee.schimke.composeai.rccreation.compose.layout.RemoteRow
import ee.schimke.composeai.rccreation.compose.layout.RemoteText
import ee.schimke.composeai.rccreation.compose.modifier.RemoteModifier
import ee.schimke.composeai.rccreation.compose.modifier.background
import ee.schimke.composeai.rccreation.compose.modifier.clickable
import ee.schimke.composeai.rccreation.compose.modifier.clip
import ee.schimke.composeai.rccreation.compose.modifier.fillMaxWidth
import ee.schimke.composeai.rccreation.compose.modifier.height
import ee.schimke.composeai.rccreation.compose.modifier.padding
import ee.schimke.composeai.rccreation.compose.modifier.size
import ee.schimke.composeai.rccreation.compose.modifier.visibility
import ee.schimke.composeai.rccreation.compose.shapes.RemoteRoundedCornerShape
import ee.schimke.composeai.rccreation.compose.state.rdp
import ee.schimke.composeai.rccreation.compose.state.rsp
import ee.schimke.composeai.rccreation.compose.text.RemoteFontWeight
import ee.schimke.composeai.rccreation.compose.text.RemoteTextOverflow
import ee.schimke.livery.capture.cmp.LiveryValues

// Heron's standard cards, drawn inside the card frame the timeline already gives an embed
// (FeatureContainer): no background of their own, the app's colours through theme roles, and the
// tap handled by the frame. The one action is the quote's `profile`: its author line opens the
// author's profile, as Heron's own quote does.

private val OnSurface = Color(0xFF1D1B20)
private val OnSurfaceVariant = Color(0xFF49454F)
private val SurfaceVariant = Color(0xFFE7E0EC)

/** `heron/link@1`: a link's preview image, then its title, description and domain. */
@Composable
@RemoteComposable
fun LinkCard(v: LiveryValues) {
    val onSurface = v.color("theme.onSurface", OnSurface)
    val onSurfaceVariant = v.color("theme.onSurfaceVariant", OnSurfaceVariant)
    RemoteColumn(RemoteModifier.fillMaxWidth()) {
        RemoteImage(
            v.image("thumbnail"),
            contentDescription = null,
            modifier = RemoteModifier.fillMaxWidth().height(180.rdp)
                .visibility(v.bool("hasThumbnail").toRemoteInt())
                .background(v.color("theme.surfaceVariant", SurfaceVariant)),
            contentScale = RemoteContentScale.Crop,
        )
        RemoteColumn(
            RemoteModifier.fillMaxWidth().padding(12.rdp),
            verticalArrangement = RemoteArrangement.spacedBy(4.rdp),
        ) {
            RemoteText(v.string("title"), color = onSurface, fontSize = 15.rsp, fontWeight = RemoteFontWeight.Bold, maxLines = 2, overflow = RemoteTextOverflow.Ellipsis)
            RemoteText(v.string("description"), color = onSurfaceVariant, fontSize = 13.rsp, maxLines = 2, overflow = RemoteTextOverflow.Ellipsis)
            RemoteText(v.string("domain"), color = onSurfaceVariant, fontSize = 12.rsp, maxLines = 1, overflow = RemoteTextOverflow.Ellipsis)
        }
    }
}

/** `heron/record@1`: a feed, list, starter pack or labeler, with its avatar beside its name. */
@Composable
@RemoteComposable
fun RecordCard(v: LiveryValues) {
    val onSurface = v.color("theme.onSurface", OnSurface)
    val onSurfaceVariant = v.color("theme.onSurfaceVariant", OnSurfaceVariant)
    RemoteColumn(
        RemoteModifier.fillMaxWidth().padding(12.rdp),
        verticalArrangement = RemoteArrangement.spacedBy(8.rdp),
    ) {
        RemoteRow(
            RemoteModifier.fillMaxWidth(),
            horizontalArrangement = RemoteArrangement.spacedBy(12.rdp),
            verticalAlignment = RemoteAlignment.CenterVertically,
        ) {
            RemoteImage(
                v.image("avatar"),
                contentDescription = null,
                modifier = RemoteModifier.size(44.rdp).clip(RemoteRoundedCornerShape(10.rdp))
                    .background(v.color("theme.surfaceVariant", SurfaceVariant)),
                contentScale = RemoteContentScale.Crop,
            )
            RemoteColumn(verticalArrangement = RemoteArrangement.spacedBy(2.rdp)) {
                RemoteText(v.string("title"), color = onSurface, fontSize = 15.rsp, fontWeight = RemoteFontWeight.Bold, maxLines = 1, overflow = RemoteTextOverflow.Ellipsis)
                RemoteText(v.string("subtitle"), color = onSurfaceVariant, fontSize = 13.rsp, maxLines = 1, overflow = RemoteTextOverflow.Ellipsis)
            }
        }
        RemoteText(
            v.string("description"),
            modifier = RemoteModifier.visibility(v.bool("hasDescription").toRemoteInt()),
            color = onSurface,
            fontSize = 14.rsp,
            maxLines = 3,
            overflow = RemoteTextOverflow.Ellipsis,
        )
        RemoteText(
            v.string("stat"),
            modifier = RemoteModifier.visibility(v.bool("hasStat").toRemoteInt()),
            color = onSurfaceVariant,
            fontSize = 13.rsp,
            maxLines = 1,
        )
    }
}

/** `heron/quote@1`: a quoted post's author line, which opens their profile, and text. */
@Composable
@RemoteComposable
fun QuoteCard(v: LiveryValues) {
    val onSurface = v.color("theme.onSurface", OnSurface)
    val onSurfaceVariant = v.color("theme.onSurfaceVariant", OnSurfaceVariant)
    // Heron's quote frame already pads its content.
    RemoteColumn(
        RemoteModifier.fillMaxWidth(),
        verticalArrangement = RemoteArrangement.spacedBy(6.rdp),
    ) {
        RemoteRow(
            RemoteModifier.fillMaxWidth().clickable(v.action("profile")),
            horizontalArrangement = RemoteArrangement.spacedBy(6.rdp),
            verticalAlignment = RemoteAlignment.CenterVertically,
        ) {
            RemoteImage(
                v.image("avatar"),
                contentDescription = null,
                modifier = RemoteModifier.size(24.rdp).clip(RemoteRoundedCornerShape(12.rdp))
                    .background(v.color("theme.surfaceVariant", SurfaceVariant)),
                contentScale = RemoteContentScale.Crop,
            )
            RemoteText(v.string("name"), color = onSurface, fontSize = 14.rsp, fontWeight = RemoteFontWeight.Bold, maxLines = 1, overflow = RemoteTextOverflow.Ellipsis)
            RemoteText(v.string("handle"), color = onSurfaceVariant, fontSize = 13.rsp, maxLines = 1, overflow = RemoteTextOverflow.Ellipsis)
            RemoteText(v.string("time"), color = onSurfaceVariant, fontSize = 13.rsp, maxLines = 1)
        }
        RemoteText(v.string("text"), color = onSurface, fontSize = 14.rsp, maxLines = 8, overflow = RemoteTextOverflow.Ellipsis)
    }
}

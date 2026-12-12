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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import com.tunjid.heron.data.core.models.RcCard
import com.tunjid.heron.data.core.types.PostUri
import ee.schimke.livery.client.Bindings
import ee.schimke.livery.compose.LiverySlot
import ee.schimke.livery.compose.material3.toLiveryTheme
import kotlinx.serialization.json.JsonObject

/**
 * Plays the [card] a post carries in a template from the signed catalog, or draws [fallback], the
 * post's own embed, where it can't: while it plans, where cards can't play, when the catalog has no
 * template for its contract, or when its data doesn't bind.
 */
@Composable
internal fun RcCardSlot(
    card: RcCard.Payload,
    postUri: PostUri,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit,
) {
    val livery = RcCards.livery ?: return fallback()
    val votes by RcCards.localVotes.collectAsState()
    val vote = votes[postUri.uri]
    val data = remember(card, vote) { RcCards.data(card, vote) } ?: return fallback()
    val theme = MaterialTheme.colorScheme.toLiveryTheme()
    LiverySlot(
        item = postUri,
        data = CardData(data, theme),
        host = livery.host,
        modifier = modifier,
        fallback = { fallback() },
        slotId = RcCards.SlotId,
    ) {
        RcCards.plan(
            livery = livery,
            card = card,
            postUri = postUri,
            data = data,
            theme = theme,
        )
    }
}

/** What a card draws: new data or colours update the card in place. */
private data class CardData(
    val data: JsonObject,
    val theme: Bindings,
)

/**
 * Draws one of Heron's own cards ([StandardCards]) from the signed catalog's template for
 * [contract], or [fallback], Heron's composable for it, wherever the catalog can't: where cards
 * can't play, before the catalog has a template for [contract], or when [data] is null or doesn't
 * bind. [key] identifies what the card shows, so each keeps its own slot.
 *
 * [minor] is the contract minor Heron implements for [contract]. [actions] are the contract's
 * actions this card handles, by action name: a template plays only if it emits every one of them,
 * so a template from before an action existed never takes a tap Heron's own card offers.
 */
@Composable
internal fun StandardCardSlot(
    contract: String,
    key: String,
    data: JsonObject?,
    modifier: Modifier = Modifier,
    minor: Int? = null,
    actions: Map<String, () -> Unit> = emptyMap(),
    fallback: @Composable () -> Unit,
) {
    val livery = RcCards.livery ?: return fallback()
    if (data == null) return fallback()
    val currentActions by rememberUpdatedState(actions)
    val actionNames = actions.keys
    if (actionNames.isNotEmpty()) {
        DisposableEffect(key, actionNames) {
            val handlers = actionNames.associateWith<String, () -> Unit> { name ->
                { currentActions[name]?.invoke() }
            }
            RcCards.registerActions(
                itemId = key,
                handlers = handlers,
            )
            onDispose {
                RcCards.unregisterActions(
                    itemId = key,
                    handlers = handlers,
                )
            }
        }
    }
    val theme = MaterialTheme.colorScheme.toLiveryTheme()
    LiverySlot(
        item = key,
        data = CardData(data, theme),
        host = livery.host,
        modifier = modifier,
        fallback = { fallback() },
        slotId = RcCards.SlotId,
    ) {
        RcCards.plan(
            livery = livery,
            contract = contract,
            itemId = key,
            data = data,
            theme = theme,
            minor = minor,
            requiredActions = actionNames,
        )
    }
}

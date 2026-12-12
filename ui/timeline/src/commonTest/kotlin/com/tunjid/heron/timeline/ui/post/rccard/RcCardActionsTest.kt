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

import ee.schimke.livery.client.Bindings
import ee.schimke.livery.client.LoadedTemplate
import ee.schimke.livery.client.PlanResult
import ee.schimke.livery.client.RenderPlan
import ee.schimke.livery.protocol.Contract
import ee.schimke.livery.protocol.Target
import ee.schimke.livery.protocol.TemplateEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import okio.ByteString

class RcCardActionsTest {

    @Test
    fun requireActions_aTemplateThatEmitsThem_plays() {
        val plan = ready(
            emits = listOf(StandardCards.QuoteProfileAction),
        )
        assertSame(
            expected = plan,
            actual = RcCards.requireActions(
                plan = plan,
                actions = setOf(StandardCards.QuoteProfileAction),
            ),
        )
    }

    @Test
    fun requireActions_aTemplateFromBeforeTheAction_fallsBack() {
        val result = RcCards.requireActions(
            plan = ready(
                emits = emptyList(),
            ),
            actions = setOf(StandardCards.QuoteProfileAction),
        )
        assertEquals(
            expected = PlanResult.Fallback("template doesn't emit profile"),
            actual = result,
        )
    }

    @Test
    fun requireActions_withoutRequiredActions_keepsThePlan() {
        val plan = ready(
            emits = emptyList(),
        )
        assertSame(
            expected = plan,
            actual = RcCards.requireActions(
                plan = plan,
                actions = emptySet(),
            ),
        )
    }

    @Test
    fun requireActions_aFallback_staysAFallback() {
        val fallback = PlanResult.Fallback("no template")
        assertIs<PlanResult.Fallback>(
            value = RcCards.requireActions(
                plan = fallback,
                actions = setOf(StandardCards.QuoteProfileAction),
            ),
        )
    }

    @Test
    fun registerActions_twoCardsOfOnePost_eachKeepItsRegistration() {
        val calls = mutableListOf<String>()
        val first = mapOf<String, () -> Unit>("profile" to { calls += "first" })
        val second = mapOf<String, () -> Unit>("profile" to { calls += "second" })
        RcCards.registerActions(
            itemId = ItemId,
            handlers = first,
        )
        RcCards.registerActions(
            itemId = ItemId,
            handlers = second,
        )
        RcCards.unregisterActions(
            itemId = ItemId,
            handlers = second,
        )
        RcCards.actionHandler(
            itemId = ItemId,
            action = "profile",
        )?.invoke()
        RcCards.unregisterActions(
            itemId = ItemId,
            handlers = first,
        )
        assertEquals(
            expected = listOf("first"),
            actual = calls,
        )
        assertNull(
            actual = RcCards.actionHandler(
                itemId = ItemId,
                action = "profile",
            ),
        )
    }

    private fun ready(
        emits: List<String>,
    ) = PlanResult.Ready(
        plan = RenderPlan(
            template = LoadedTemplate(
                entry = TemplateEntry(
                    sha256 = "0".repeat(64),
                    bytes = 0,
                    designId = "quote-card",
                    contract = StandardCards.Quote,
                    target = Target(
                        surface = "in-app",
                        rcApiLevel = 7,
                    ),
                    emits = emits,
                ),
                design = null,
                bytes = ByteString.EMPTY,
                origin = LoadedTemplate.Origin.Fresh,
                contract = null,
            ),
            contract = Contract(
                id = "heron/quote",
                major = 1,
            ),
            bindings = Bindings.EMPTY,
        ),
    )
}

private const val ItemId = "at://did:plc:alice/app.bsky.feed.post/3kquoted"

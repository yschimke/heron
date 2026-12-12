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

import ee.schimke.composeai.rccreation.compose.capture.RemoteDensityBehavior
import ee.schimke.livery.capture.CapturedTemplate
import ee.schimke.livery.capture.CatalogContracts
import ee.schimke.livery.capture.DesignFolder
import ee.schimke.livery.capture.cmp.LiveryCapture
import ee.schimke.livery.capture.cmp.LiveryValues
import ee.schimke.livery.protocol.SizeRange
import ee.schimke.livery.protocol.Surfaces
import ee.schimke.livery.protocol.Target
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/**
 * Captures each card design against its contract. A design that reads a value its contract
 * doesn't declare fails here. With `livery.capture.out` set (`:rc-cards:captureCards`), it also
 * writes each design's folder for `:rc-cards:cardCatalog`.
 */
class HeronCardsTest {
    private val catalog = File(requireNotNull(System.getProperty("heron.cards.catalog")) { "run through Gradle" })
    private val inApp = Target(Surfaces.IN_APP, 7, listOf("androidx"), size = SizeRange(minWidthDp = 240, maxWidthDp = 840))

    private fun capture(design: String, contract: String, heightDp: Int, content: @androidx.compose.runtime.Composable (LiveryValues) -> Unit) = runBlocking {
        val values = LiveryValues(CatalogContracts.contract(catalog, contract))
        val template: CapturedTemplate = LiveryCapture.capture(
            inApp,
            360,
            heightDp,
            source = mapOf("design" to design),
            densityBehavior = RemoteDensityBehavior.Dp,
        ) { content(values) }
        assertTrue(template.bytes.size > 0)
        val out = System.getProperty("livery.capture.out") ?: return@runBlocking
        DesignFolder(File(out, "designs/$design")).write(mapOf("in-app" to template))
    }

    @Test
    fun linkCard() = capture("link-card", "heron/link@1", 300) { LinkCard(it) }

    @Test
    fun recordCard() = capture("record-card", "heron/record@1", 160) { RecordCard(it) }

    @Test
    fun quoteCard() = capture("quote-card", "heron/quote@1", 160) { QuoteCard(it) }
}

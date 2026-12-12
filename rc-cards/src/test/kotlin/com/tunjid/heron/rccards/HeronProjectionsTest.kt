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

import ee.schimke.livery.capture.CatalogContracts
import ee.schimke.livery.projection.Projector
import ee.schimke.livery.protocol.Projection
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

/**
 * Every projection in the catalog compiles, names only its contract's inputs, and projects and
 * binds each of its examples: what `livery build` refuses, checked before publishing.
 */
class HeronProjectionsTest {

    private val catalog = File(requireNotNull(System.getProperty("heron.cards.catalog")) { "run through Gradle" })

    private val json = Json { ignoreUnknownKeys = true }

    private val projections: List<Projection> =
        catalog.resolve("projections")
            .listFiles { file -> file.extension == "json" }
            .orEmpty()
            .sortedBy { it.name }
            .map { json.decodeFromString(Projection.serializer(), it.readText()) }

    @Test
    fun projectionsAreDeclaredWell() {
        assertTrue(projections.isNotEmpty(), "no projections in $catalog")
        for (projection in projections) {
            val contract = CatalogContracts.contract(catalog, projection.contract)
            assertEquals(emptyList(), Projector.declarationProblems(projection, contract), projection.id)
        }
    }

    @Test
    fun everyExampleProjectsAndBinds() {
        val projector = Projector()
        for (projection in projections) {
            val contract = CatalogContracts.contract(catalog, projection.contract)
            assertTrue(projection.examples.isNotEmpty(), "${projection.id} has no examples")
            for ((name, example) in projection.examples) {
                val applied = projector.apply(projection, contract, example.value, example.context)
                assertIs<Projector.Applied.Ok>(applied, "${projection.id} example $name: $applied")
            }
        }
    }
}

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

// Heron's cards as Livery templates. The designs are Kotlin (src/test/.../HeronCardDesigns.kt),
// captured on the JVM by captureCards; cardCatalog lays the captures over the hand-written source
// tree (catalog/: catalog.json, contracts, each design.json) as build/catalog, which
// scripts/rc-cards/publish-catalog.sh builds, signs and publishes.
plugins {
    kotlin("jvm")
    alias(libs.plugins.composeCompiler)
    id("kotlin-jvm-convention")
}

dependencies {
    testImplementation(libs.livery.capture.cmp)
    testImplementation(libs.livery.projection)
    testImplementation(libs.kotlinx.coroutines.core)
    testImplementation(kotlin("test"))
}

val catalogSource = layout.projectDirectory.dir("catalog")
val captured = layout.buildDirectory.dir("captured")

val captureCards by tasks.registering(Test::class) {
    description = "Captures Heron's Compose-authored card designs into build/captured."
    val unitTest = tasks.named<Test>("test")
    testClassesDirs = files(unitTest.map { it.testClassesDirs })
    classpath = files(unitTest.map { it.classpath })
    filter { includeTestsMatching("*.HeronCardsTest") }
    inputs.dir(catalogSource.dir("contracts")).withPathSensitivity(PathSensitivity.RELATIVE)
    outputs.dir(captured)
    val out = captured.get().asFile
    systemProperty("livery.capture.out", out.absolutePath)
    systemProperty("heron.cards.catalog", catalogSource.asFile.absolutePath)
    doFirst { out.deleteRecursively() }
}

tasks.named<Test>("test") {
    systemProperty("heron.cards.catalog", catalogSource.asFile.absolutePath)
}

val cardCatalog by tasks.registering(Sync::class) {
    description = "Builds the card catalog source tree, with its captured designs, into build/catalog."
    into(layout.buildDirectory.dir("catalog"))
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from(files(captured).builtBy(captureCards))
    from(catalogSource)
}

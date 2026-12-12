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

import ee.schimke.livery.client.Crypto

/**
 * What playing cards needs from each platform.
 */
internal expect object RcCardPlatform {
    /**
     * Checks catalog signatures, or null where Livery has no Ed25519 verifier yet (iOS), and cards
     * draw as their posts' link cards.
     */
    val crypto: Crypto?

    /**
     * An unsigned catalog to play instead of the published one, for trying templates before they
     * are signed: `HERON_RC_CATALOG`, a catalog's base URL, on desktop only. Null otherwise.
     */
    val developmentCatalogUrl: String?
}

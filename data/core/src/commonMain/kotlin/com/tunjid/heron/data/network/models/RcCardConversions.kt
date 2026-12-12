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

package com.tunjid.heron.data.network.models

import com.tunjid.heron.data.core.models.RcCard
import com.tunjid.heron.data.network.BlueskyJson
import com.tunjid.heron.data.utilities.read
import ee.schimke.rc.Payload as LexiconRcPayload
import kotlinx.serialization.SerializationException
import sh.christian.ozone.api.model.JsonContent

/**
 * The card a post record carries under [RcCard.POST_KEY], or null when it has none.
 *
 * The key isn't part of `app.bsky.feed.post`, so it is read from the record's JSON. A card that
 * doesn't match `ee.schimke.rc.defs#payload` is dropped: the post still shows its text and link
 * card, as it does in clients that don't know about cards.
 */
internal fun JsonContent.rcCardPayloadOrNull(): RcCard.Payload? {
    val element = read { this[RcCard.POST_KEY] } ?: return null
    val payload = try {
        BlueskyJson.decodeFromJsonElement(LexiconRcPayload.serializer(), element)
    } catch (_: SerializationException) {
        return null
    } catch (_: IllegalArgumentException) {
        // A field over its lexicon limit.
        return null
    }
    return RcCard.Payload(
        contract = payload.contract,
        data = BlueskyJson.encodeToString(JsonContent.serializer(), payload.data),
        design = payload.design,
        sha256 = payload.sha256,
        text = payload.text,
    )
}

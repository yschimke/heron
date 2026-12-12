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

import com.tunjid.heron.data.core.models.RcCard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

class RcCardDataTest {

    @Test
    fun noVote_bindsTheCardsDataAsItIs() {
        assertEquals<JsonElement?>(
            Json.parseToJsonElement(PollData),
            RcCards.data(poll(), vote = null),
        )
    }

    @Test
    fun vote_marksTheChosenOption() {
        assertEquals<JsonElement?>(
            Json.parseToJsonElement(
                """
                {
                    "question": "Lunch?",
                    "options": [
                        { "label": "Tacos" },
                        { "label": "Ramen", "mark": "✓" }
                    ]
                }
                """,
            ),
            RcCards.data(poll(), vote = 1),
        )
    }

    @Test
    fun voteOutsideTheOptions_marksNothing() {
        assertEquals<JsonElement?>(
            Json.parseToJsonElement(PollData),
            RcCards.data(poll(), vote = 7),
        )
    }

    @Test
    fun vote_onlyMarksPolls() {
        val card = poll().copy(contract = "promo/banner@1")
        assertEquals<JsonElement?>(
            Json.parseToJsonElement(PollData),
            RcCards.data(card, vote = 0),
        )
    }

    @Test
    fun dataThatIsNotAnObject_cannotBind() {
        assertNull(RcCards.data(poll().copy(data = "[1, 2]"), vote = null))
        assertNull(RcCards.data(poll().copy(data = "not json"), vote = null))
    }
}

private const val PollData = """
{
    "question": "Lunch?",
    "options": [
        { "label": "Tacos" },
        { "label": "Ramen" }
    ]
}
"""

private fun poll() = RcCard.Payload(
    contract = "social/poll@1",
    data = PollData,
    text = "Lunch? Tacos / Ramen",
)

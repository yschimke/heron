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

package com.tunjid.heron.timeline.ui.post

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RcDocumentUrlTest {

    @Test
    fun anHttpsLinkToAnRcFileIsADocument() {
        assertTrue("https://example.com/cards/poll.rc".isRcDocumentUrl())
        assertTrue("https://example.com/cards/poll.RC?v=2#top".isRcDocumentUrl())
        assertTrue(
            "https://raw.githubusercontent.com/yschimke/rc-players/main/a/TitleCard.rc"
                .isRcDocumentUrl(),
        )
    }

    @Test
    fun otherLinksAreNot() {
        assertFalse("http://example.com/cards/poll.rc".isRcDocumentUrl())
        assertFalse("https://example.rc".isRcDocumentUrl())
        assertFalse("https://example.com/poll.rc.html".isRcDocumentUrl())
        assertFalse("https://example.com/page?file=poll.rc".isRcDocumentUrl())
        assertFalse("at://did:plc:abc/app.bsky.feed.post/3abc".isRcDocumentUrl())
    }
}

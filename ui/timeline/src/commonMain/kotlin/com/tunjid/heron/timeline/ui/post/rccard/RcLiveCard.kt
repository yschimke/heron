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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.tunjid.heron.data.core.models.RcCard
import com.tunjid.heron.data.core.types.PostUri
import com.tunjid.heron.data.platform.platformHttpClient
import ee.schimke.composeai.rcplayer.compose.ExperimentalRcPlayerApi
import ee.schimke.composeai.rcplayer.compose.RcStreamPlayer
import ee.schimke.composeai.rcplayer.editstream.RcStreamMessage
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.readRawBytes
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

/**
 * Draws an `ee.schimke.rc.card` record: its live stream while it has one, otherwise its data in the
 * catalog's template for its contract, as a card inside a post would be ([RcCardSlot]). [fallback],
 * the post's link card, is drawn where neither can.
 */
@Composable
internal fun RcRecordCardSlot(
    card: RcCard,
    postUri: PostUri,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit,
) {
    val payload = remember(card) {
        RcCard.Payload(
            contract = card.contract,
            data = card.data,
            design = card.design,
            sha256 = card.sha256,
            text = card.text,
        )
    }
    val template: @Composable () -> Unit = {
        RcCardSlot(
            card = payload,
            postUri = postUri,
            modifier = modifier,
            fallback = fallback,
        )
    }
    val live = card.live
    if (live == null) template()
    else RcLiveCard(
        live = live,
        modifier = modifier,
        // Until the stream's first version arrives, and if it never does.
        waiting = template,
    )
}

/**
 * Plays [live], a card that changes as its author's server recomposes it: rc-players' stream
 * player, following the stream over its HTTP long-poll binding ([RcLongPoll]). A tap on the card is
 * an event up the stream, which the server's composition handles. [waiting] is drawn until the
 * first version arrives.
 */
@OptIn(ExperimentalRcPlayerApi::class)
@Composable
internal fun RcLiveCard(
    live: RcCard.Live,
    modifier: Modifier = Modifier,
    waiting: @Composable () -> Unit,
) {
    val poll = remember(live) {
        RcLongPoll(
            client = RcLongPoll.client,
            url = live.url.uri.trimEnd('/'),
            initialStream = live.stream.toULongOrNull()?.toLong() ?: 0L,
        )
    }
    val drawn by poll.drawn.collectAsState()
    Box(modifier) {
        if (!drawn) waiting()
        RcStreamPlayer(
            downstream = poll.downstream,
            onUpstream = poll::send,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * The RC stream's HTTP long-poll binding (rc-players `RC_STREAM_CHAT.md`), as a player's transport:
 * `GET <url>/next?stream=&held=` answers with the frames a player holding `held` is missing, held
 * open until there are some; `POST <url>/up` takes the player's events.
 *
 * Each poll names what the player now holds, which it says upstream: its `Hello` on each `Start`,
 * then an `Ack` once it has drawn a version. [downstream] is collected one message at a time, so the
 * player has answered each poll's frames before the next poll goes out.
 */
internal class RcLongPoll(
    private val client: HttpClient,
    private val url: String,
    initialStream: Long,
) {
    private var stream: Long = initialStream
    private var held: Long = 0L
    private val shown = MutableStateFlow(false)

    /** Whether the player has a version to draw. */
    val drawn: StateFlow<Boolean> = shown.asStateFlow()

    val downstream: Flow<RcStreamMessage.Downstream> = flow {
        var failures = 0
        while (true) {
            val messages = try {
                val response = client.get(
                    "$url/next?stream=${stream.toULong()}&held=${held.toULong()}" +
                        "&features=${RcStreamMessage.FEATURE_REMAP}",
                )
                when {
                    response.status == HttpStatusCode.NoContent -> emptyList()
                    response.status.isSuccess() ->
                        RcStreamMessage.decodeFrames(response.readRawBytes())
                    else -> error("${response.status}")
                }.also {
                    // Only an answer the player can use resets the backoff.
                    failures = 0
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The server is away: try again, less often each time.
                failures++
                delay(minOf(30_000L, 1_000L shl minOf(failures, 5)))
                continue
            }
            for (message in messages) {
                if (message !is RcStreamMessage.Downstream) continue
                if (message is RcStreamMessage.Start) stream = message.stream
                emit(message)
                if (message is RcStreamMessage.Changeset || message is RcStreamMessage.Document) {
                    shown.value = true
                }
                // Done: the last version stays on screen, and there is nothing more to ask for.
                if (message is RcStreamMessage.End) return@flow
            }
        }
    }

    /** What the player says: what it holds goes in the next poll, its events are posted now. */
    fun send(message: RcStreamMessage.Upstream) {
        when (message) {
            is RcStreamMessage.Hello -> held = message.held
            is RcStreamMessage.Ack -> held = message.version
            is RcStreamMessage.Resync -> held = message.held
            is RcStreamMessage.Event -> scope.launch {
                try {
                    client.post("$url/up") {
                        setBody(RcStreamMessage.encodeFrames(listOf(message)))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // A lost tap: the card shows it never counted.
                }
            }
            // A poll names no display: the card lays itself out at the player's width.
            else -> Unit
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        /** Long-polls stay open for up to 25 seconds. */
        val client: HttpClient by lazy {
            platformHttpClient {
                install(HttpTimeout) {
                    requestTimeoutMillis = 40_000
                    socketTimeoutMillis = 40_000
                }
            }
        }
    }
}

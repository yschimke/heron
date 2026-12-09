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

import androidx.collection.LruCache
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import com.tunjid.heron.data.core.models.ExternalEmbed
import com.tunjid.heron.data.core.types.GenericUri
import com.tunjid.heron.data.platform.platformHttpClient
import ee.schimke.composeai.rcplayer.compose.RcComposeExecutionLimits
import ee.schimke.composeai.rcplayer.compose.RcComposePlayer
import ee.schimke.composeai.rcplayer.compose.RcPreparedDocument
import ee.schimke.composeai.rcplayer.compose.RcPreparedDocumentCache
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.io.readByteArray

/**
 * An https link whose path ends in `.rc` is a Remote Compose document, drawn in place of the link
 * preview. Other clients show the ordinary link card.
 */
internal val ExternalEmbed.isRcDocument: Boolean
    get() = uri.uri.isRcDocumentUrl()

internal fun String.isRcDocumentUrl(): Boolean {
    if (!startsWith(prefix = "https://", ignoreCase = true)) return false
    val path = substringBefore('#')
        .substringBefore('?')
        .substringAfter(delimiter = "://")
    return path.contains('/') && path.endsWith(suffix = ".rc", ignoreCase = true)
}

/**
 * Draws the document at [uri], or [fallback] while it loads or if it can't be read.
 */
@Composable
internal fun RcCard(
    uri: GenericUri,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit,
) {
    val prepared by produceState(
        initialValue = RcCards.peek(uri),
        key1 = uri,
    ) {
        value = RcCards.peek(uri)
        if (value == null) value = RcCards.load(uri)
    }
    when (val document = prepared) {
        null -> fallback()
        else -> RcComposePlayer(
            prepared = document,
            executionLimits = RcCards.executionLimits,
            modifier = modifier
                .fillMaxWidth()
                .aspectRatio(ratio = document.aspectRatio),
        )
    }
}

private val RcPreparedDocument.aspectRatio: Float
    get() {
        val header = document.header
        if (header.width <= 0 || header.height <= 0) return DefaultAspectRatio
        return (header.width.toFloat() / header.height).coerceAtLeast(MinAspectRatio)
    }

private object RcCards {
    val executionLimits = RcComposeExecutionLimits()

    private val client by lazy { platformHttpClient() }
    private val prepared = RcPreparedDocumentCache(
        maxDocuments = 32,
    )
    private val bytesByUrl = object : LruCache<String, ByteArray>(MaxCachedBytes) {
        override fun sizeOf(
            key: String,
            value: ByteArray,
        ): Int = value.size
    }

    fun peek(
        uri: GenericUri,
    ): RcPreparedDocument? = bytesByUrl[uri.uri]?.let { bytes ->
        prepared.peek(bytes = bytes)
    }

    suspend fun load(
        uri: GenericUri,
    ): RcPreparedDocument? = try {
        val bytes = bytesByUrl[uri.uri] ?: fetch(uri)?.also { bytesByUrl.put(uri.uri, it) }
        bytes?.let { prepared.prepare(bytes = it) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun fetch(
        uri: GenericUri,
    ): ByteArray? = client.prepareGet(urlString = uri.uri).execute { response ->
        if (!response.status.isSuccess()) return@execute null
        val length = response.contentLength()
        if (length != null && length > MaxDocumentBytes) return@execute null
        response.bodyAsChannel()
            .readRemaining(max = MaxDocumentBytes + 1L)
            .readByteArray()
            .takeIf { it.size <= MaxDocumentBytes }
    }
}

private const val DefaultAspectRatio = 4f / 3f
private const val MinAspectRatio = 0.5f
private const val MaxDocumentBytes = 1_000_000
private const val MaxCachedBytes = 8_000_000

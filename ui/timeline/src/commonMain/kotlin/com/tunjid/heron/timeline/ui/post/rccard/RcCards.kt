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
import com.tunjid.heron.data.core.types.PostUri
import com.tunjid.heron.data.platform.platformHttpClient
import ee.schimke.livery.client.ActionRouter
import ee.schimke.livery.client.Bindings
import ee.schimke.livery.client.Clock
import ee.schimke.livery.client.EventSink
import ee.schimke.livery.client.GitHubReleaseSource
import ee.schimke.livery.client.ImageResolver
import ee.schimke.livery.client.KtorFetcher
import ee.schimke.livery.client.MemoryBlobStore
import ee.schimke.livery.client.MemoryKeyValueStore
import ee.schimke.livery.client.PlanResult
import ee.schimke.livery.client.RenderPlan
import ee.schimke.livery.client.SlotPlanner
import ee.schimke.livery.client.StaticSource
import ee.schimke.livery.client.TemplateQuery
import ee.schimke.livery.client.TemplateRepository
import ee.schimke.livery.client.TrustPolicy
import ee.schimke.livery.client.TrustedKey
import ee.schimke.livery.client.liveryDefaults
import ee.schimke.livery.compose.LiveryHost
import ee.schimke.livery.protocol.FeedItem
import ee.schimke.livery.protocol.PlayerCapabilities
import ee.schimke.livery.protocol.Surfaces
import ee.schimke.livery.protocol.TemplateRef
import kotlin.coroutines.cancellation.CancellationException
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okio.ByteString.Companion.toByteString

/**
 * The cards' signed catalog: Livery templates published as GitHub release assets, and the key
 * their manifest is signed with. A card plays only in a template from this catalog.
 */
internal object RcCardCatalog {
    // The fork's own releases for now, under one tag so app releases never replace it as "latest".
    // scripts/rc-cards/publish-catalog.sh publishes rc-cards/catalog there.
    const val OWNER = "yschimke"
    const val REPO = "heron"
    const val TAG = "rc-cards"

    /**
     * The catalog key's id, as passed to `livery build --key-id`. For now it is Livery's published
     * development key (`DevelopmentKey` from Livery 0.30.0), which anyone can sign
     * with: replace both values with a key of the fork's own before a build goes to real users.
     */
    private val KeyId: String? = "livery-development"

    /** The raw 32-byte Ed25519 public key `livery keygen` writes to `<name>.pub`, base64. */
    private val PublicKey: String? = "PT63XpujRrGmKje4SKqE0SIijfivy5L9sJVABYsiAiI="

    /** Without a key, cards draw as their posts' link cards. */
    val trustedKey: TrustedKey? = trustedKey(KeyId, PublicKey)

    @OptIn(ExperimentalEncodingApi::class)
    fun trustedKey(
        keyId: String?,
        publicKey: String?,
    ): TrustedKey? {
        if (keyId.isNullOrBlank() || publicKey.isNullOrBlank()) return null
        val bytes = Base64.decode(publicKey.trim())
        require(bytes.size == 32) { "an Ed25519 public key is 32 bytes, not ${bytes.size}" }
        return TrustedKey(keyId, bytes.toByteString())
    }
}

/**
 * The Livery host every card in the timeline shares, so a card after the first of its template
 * draws complete on its first frame.
 */
internal object RcCards {

    /** What Heron's Remote Compose player plays: rc-players' Compose player, in a post. */
    val InApp = PlayerCapabilities(
        surface = Surfaces.IN_APP,
        maxRcApiLevel = 7,
        profiles = setOf("androidx"),
    )

    const val SlotId = "timeline"

    /** The hosts card images load from: Bluesky's image CDN. */
    private val ImageHosts = setOf("cdn.bsky.app")

    /** The `app:vote` action of `social/poll@1`. */
    private const val VoteAction = "app:vote"

    /** The `app:profile` action of `heron/quote@1`. */
    private const val ProfileAction = "app:profile"

    private val clock = Clock { kotlin.time.Clock.System.now().toEpochMilliseconds() }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val votes = MutableStateFlow<Map<String, Int>>(emptyMap())

    /**
     * The actions each card on screen handles, by its plan's decision id: one entry per mounted
     * card, as two posts can quote the same post.
     */
    private val slotActions =
        MutableStateFlow<Map<String, List<Map<String, () -> Unit>>>>(emptyMap())

    /** The option each card was voted for in this session, by post URI. */
    val localVotes: StateFlow<Map<String, Int>> = votes.asStateFlow()

    /** The host and planner, or null where cards can't play and draw as link cards. */
    val livery: Livery? by lazy(::createLivery)

    class Livery(
        val host: LiveryHost,
        val planner: SlotPlanner,
        /** The catalog, for the projections that draw records Heron has no code for. */
        val repository: TemplateRepository,
    )

    /**
     * Plans one of Heron's own cards ([StandardCards]) for [contract], keyed by [itemId], with the
     * catalog's current design for it. [minor] is the contract minor Heron implements, and a
     * template that doesn't emit every one of [requiredActions] falls back.
     */
    suspend fun plan(
        livery: Livery,
        contract: String,
        itemId: String,
        data: JsonObject,
        theme: Bindings,
        minor: Int? = null,
        requiredActions: Set<String> = emptySet(),
    ): PlanResult = try {
        requireActions(
            plan = livery.planner.forAppData(
                query = TemplateQuery(
                    contract = contract,
                    caps = InApp,
                    minor = minor,
                ),
                data = data,
                extra = theme,
                decisionId = itemId,
            ),
            actions = requiredActions,
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        PlanResult.Fallback(e.message ?: "unplayable card")
    }

    /**
     * Plans [card] for the post at [postUri], with [data] bound to its contract and [theme] for
     * its colour roles. A card that pins an exact template plays only that one; a card that asks
     * for a design plays it when the catalog has it, and the contract's current design otherwise.
     */
    suspend fun plan(
        livery: Livery,
        card: RcCard.Payload,
        postUri: PostUri,
        data: JsonObject,
        theme: Bindings,
    ): PlanResult = try {
        val query = TemplateQuery(
            contract = card.contract,
            caps = InApp,
        )
        val sha256 = card.sha256
        val design = card.design
        when {
            sha256 != null -> livery.planner.forFeedItem(
                query = query,
                item = FeedItem(
                    id = postUri.uri,
                    template = TemplateRef(
                        sha256 = sha256,
                        contract = card.contract,
                    ),
                    data = data,
                ),
                extra = theme,
            )
            design != null -> livery.planner.forAppData(
                queries = listOf(query.copy(designId = design), query),
                data = data,
                extra = theme,
                decisionId = postUri.uri,
            )
            else -> livery.planner.forAppData(
                query = query,
                data = data,
                extra = theme,
                decisionId = postUri.uri,
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // A contract id that doesn't parse, for one: the post draws its link card.
        PlanResult.Fallback(e.message ?: "unplayable card")
    }

    /**
     * [plan], or a fallback when its template can't emit one of [actions]: a template published
     * before the contract had them would drop a tap Heron's own card handles.
     */
    fun requireActions(
        plan: PlanResult,
        actions: Set<String>,
    ): PlanResult {
        if (plan !is PlanResult.Ready || actions.isEmpty()) return plan
        val missing = actions - plan.plan.template.entry.emits.toSet()
        return if (missing.isEmpty()) plan
        else PlanResult.Fallback("template doesn't emit ${missing.sorted().joinToString()}")
    }

    /**
     * Routes the contract actions named in [handlers] for a card keyed [itemId] (its plan's
     * decision id) to them, until [unregisterActions]. Every card mounted with the same key keeps
     * its own registration; an action goes to the latest still mounted.
     */
    fun registerActions(
        itemId: String,
        handlers: Map<String, () -> Unit>,
    ) = slotActions.update { it + (itemId to it[itemId].orEmpty() + listOf(handlers)) }

    /** Stops routing to [handlers], one card's registration for [itemId]. */
    fun unregisterActions(
        itemId: String,
        handlers: Map<String, () -> Unit>,
    ) = slotActions.update { all ->
        val remaining = all[itemId].orEmpty().filterNot { it === handlers }
        if (remaining.isEmpty()) all - itemId else all + (itemId to remaining)
    }

    /** The handler for [action] of the card keyed [itemId]: the latest one mounted. */
    fun actionHandler(
        itemId: String,
        action: String,
    ): (() -> Unit)? = slotActions.value[itemId]
        ?.lastOrNull { action in it }
        ?.get(action)

    /**
     * The data [card] binds, with the [vote] made in this session marked on its option. Null when
     * the card's data isn't a JSON object.
     */
    fun data(
        card: RcCard.Payload,
        vote: Int?,
    ): JsonObject? {
        val data = try {
            Json.parseToJsonElement(card.data) as? JsonObject
        } catch (_: IllegalArgumentException) {
            null
        } ?: return null
        if (vote == null || !card.contract.startsWith(PollContractPrefix)) return data
        val options = data["options"] as? JsonArray ?: return data
        return JsonObject(
            data + (
                "options" to JsonArray(
                    options.mapIndexed { index, option ->
                        if (index != vote || option !is JsonObject) option
                        else JsonObject(option + ("mark" to JsonPrimitive(VotedMark)))
                    },
                )
                ),
        )
    }

    private fun createLivery(): Livery? {
        val crypto = RcCardPlatform.crypto ?: return null
        val developmentCatalog = RcCardPlatform.developmentCatalogUrl
        val trustedKey = RcCardCatalog.trustedKey
        val (source, trust) = when {
            developmentCatalog != null ->
                StaticSource(developmentCatalog) to TrustPolicy.AllowUnsigned
            trustedKey != null ->
                GitHubReleaseSource(RcCardCatalog.OWNER, RcCardCatalog.REPO, RcCardCatalog.TAG) to
                    TrustPolicy.Signed(listOf(trustedKey))
            else -> return null
        }
        // Heron's client, so catalog and image downloads get the same TLS checks as the API.
        val fetcher = KtorFetcher(client = platformHttpClient { liveryDefaults() })
        val repository = TemplateRepository(
            source = source,
            fetcher = fetcher,
            crypto = crypto,
            trust = trust,
            blobs = MemoryBlobStore(),
            kv = MemoryKeyValueStore(),
            clock = clock,
            targets = listOf(InApp),
        )
        val events = EventSink { }
        val actions = ActionRouter(
            handlers = mapOf(
                VoteAction to { plan, _, args -> vote(plan, args) },
                ProfileAction to { plan, action, _ -> slotAction(plan, action) },
            ),
            // Cards open no links until the catalog says which.
            urlAllowlist = { false },
            events = events,
            clock = clock,
        )
        scope.launch {
            while (true) {
                repository.refresh()
                delay(RefreshInterval)
            }
        }
        return Livery(
            host = LiveryHost(
                repository = repository,
                actions = actions,
                events = events,
                clock = clock,
                // Avatars, banners and link thumbnails, as the AppView serves them.
                images = ImageResolver(
                    repository = repository,
                    fetcher = fetcher,
                    crypto = crypto,
                    directHosts = ImageHosts,
                ),
            ),
            planner = SlotPlanner(repository, events, clock),
            repository = repository,
        )
    }

    /** Runs the card's own handler for [action], on the main thread, where it navigates. */
    private suspend fun slotAction(
        plan: RenderPlan,
        action: String,
    ) {
        val itemId = plan.decisionId ?: return
        val handler = actionHandler(
            itemId = itemId,
            action = action,
        ) ?: return
        withContext(Dispatchers.Main) { handler() }
    }

    private fun vote(
        plan: RenderPlan,
        args: Map<String, String>,
    ) {
        val postUri = plan.decisionId ?: plan.feedItem?.id ?: return
        val option = args["option"]?.toIntOrNull() ?: return
        votes.update { it + (postUri to option) }
    }
}

private const val PollContractPrefix = "social/poll@"
private const val VotedMark = "✓"
private val RefreshInterval = 30.minutes

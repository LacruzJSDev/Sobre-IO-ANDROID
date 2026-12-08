package dev.lacruzjs.sobreio.data.realtime

import dev.lacruzjs.sobreio.data.cache.CacheScope
import dev.lacruzjs.sobreio.data.cache.QueryCache
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.broadcast.BroadcastPayload
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class SupabaseGroupChangeFeed(
    private val client: SupabaseClient,
    private val cache: QueryCache,
) : GroupChangeFeed {

    private val _remoteChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    override val remoteChanges: SharedFlow<Unit> = _remoteChanges.asSharedFlow()

    @OptIn(FlowPreview::class)
    override fun follow(groupId: String): Flow<Unit> {
        // The scopes of the notices that arrive together, joined: the debounce keeps only the last notice
        val pending = mutableSetOf<CacheScope>()
        val pendingLock = Mutex()
        return notices(groupId)
            .retryWhen { _, _ ->
                delay(RETRY_DELAY_MS)
                true
            }
            .onEach { scopes -> pendingLock.withLock { pending += scopes } }
            .debounce(DEBOUNCE_MS)
            .map { pendingLock.withLock { pending.toSet().also { pending.clear() } } }
            .filter { it.isNotEmpty() }
            .onEach { scopes ->
                cache.invalidate(scopes)
                _remoteChanges.tryEmit(Unit)
            }
            .map { }
    }

    private fun notices(groupId: String): Flow<Set<CacheScope>> = channelFlow {
        val channel = client.channel("$TOPIC_PREFIX$groupId") { isPrivate = true }
        launch {
            channel.broadcastFlow(EVENT).collect { notice ->
                send(scopesOfNotice((notice.payload as? BroadcastPayload.Json)?.value as? JsonObject))
            }
        }
        launch {
            // The first subscription reads nothing new; a later one (after a reconnection) may have missed notices
            var subscriptions = 0
            channel.status.collect { status ->
                if (status == RealtimeChannel.Status.SUBSCRIBED && ++subscriptions > 1) send(CacheScope.ALL)
            }
        }
        channel.subscribe()
        try {
            awaitCancellation()
        } finally {
            withContext(NonCancellable) { runCatching { client.realtime.removeChannel(channel) } }
        }
    }

    private companion object {
        const val TOPIC_PREFIX = "group:"
        const val EVENT = "change"
        const val DEBOUNCE_MS = 500L
        const val RETRY_DELAY_MS = 5_000L
    }
}

/**
 * What a change notice reaches. The database names the scope of the tables a transaction changed, one notice per scope
 * (D-55): "money" for the ledger, "catalog" for the group, its members, invitations and tags. Anything else, or a notice
 * without a scope (a database from before scopes), reaches everything.
 */
internal fun scopesOfNotice(payload: JsonObject?): Set<CacheScope> =
    when ((payload?.get("scope") as? JsonPrimitive)?.takeIf { it.isString }?.content) {
        "money" -> setOf(CacheScope.Money)
        else -> CacheScope.ALL
    }

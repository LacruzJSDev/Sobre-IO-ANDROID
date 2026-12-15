package dev.lacruzjs.sobreio.data.cache

import dev.lacruzjs.sobreio.data.debug.CacheEvent
import dev.lacruzjs.sobreio.data.debug.RequestObserver
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** One read of the database: its name and every argument that changes the answer. */
data class QueryKey(val name: String, val args: List<Any?>)

/**
 * What a change can reach (plan de rendimiento, phase 1.3). [Catalog] is the reads in [QueryCache.CATALOG]: groups,
 * members, tags, legal texts and links, which only change when someone edits them. [Money] is everything else: balances,
 * movements, commitments, accounts and envelopes (their rows carry balances), the calendar. A change that only touches
 * the ledger leaves the catalog fresh; any other change, or one the app cannot place, reaches both.
 */
enum class CacheScope {
    Money, Catalog;

    companion object {
        val ALL: Set<CacheScope> = entries.toSet()
    }
}

/**
 * The app's memory of the last answer to every read, so a screen shown again paints at once instead of a spinner.
 *
 * - A value younger than [maxAge] ([catalogMaxAge] for the reads in [catalog]) and not invalidated since is **fresh**:
 *   [get] returns it without asking the database.
 * - A write (seen by [cacheInvalidationPlugin] on the HTTP client) or a realtime change **invalidates** the
 *   [CacheScope]s it reaches (both, unless it is known to touch only the ledger): values stay, so a screen can still
 *   paint them, but the next [get] of a key in those scopes asks the database.
 * - A change of user **clears** everything: nothing of one account is ever shown to another.
 * - Two screens asking the same key at once make one request: the second waits for the first and takes its value.
 *
 * Inside a [CacheOnlyPass] (see `ui/loading/Revalidate.kt`) [get] never touches the network: it returns the stored
 * value whatever its age and notes when it was not fresh, or throws [NotCachedException] when there is none.
 *
 * Failures are never stored. Only memory: no offline mode (out of scope). Every answer is reported to [observer] (the
 * debug request log; nothing in release builds).
 */
class QueryCache(
    private val maxAge: Duration = DEFAULT_MAX_AGE,
    private val catalogMaxAge: Duration = CATALOG_MAX_AGE,
    private val catalog: Set<String> = CATALOG,
    private val timeSource: TimeSource = TimeSource.Monotonic,
    private val observer: RequestObserver = RequestObserver.None,
) {
    private class Entry(val value: Any?, val storedAt: TimeMark, val generation: Long)

    private val lock = Mutex()
    private val entries = HashMap<QueryKey, Entry>()
    private val keyLocks = HashMap<QueryKey, Mutex>()
    /** Bumped for a scope on every invalidation that reaches it; an entry is stale once its scope's moved on. */
    private val generations = HashMap<CacheScope, Long>()

    private val _invalidations = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Emits after every invalidation, so a screen on display can read again (realtime changes from other members). */
    val invalidations: SharedFlow<Unit> = _invalidations.asSharedFlow()

    suspend fun <T> get(name: String, vararg args: Any?, fetch: suspend () -> Result<T>): Result<T> =
        get(QueryKey(name, args.toList()), fetch)

    @Suppress("UNCHECKED_CAST")
    suspend fun <T> get(key: QueryKey, fetch: suspend () -> Result<T>): Result<T> {
        currentCoroutineContext()[CacheOnlyPass]?.let { pass ->
            val (entry, fresh) = lock.withLock { entries[key]?.let { it to isFresh(key, it) } } ?: run {
                observer.cache(CacheEvent.Missing, key.name)
                throw NotCachedException()
            }
            if (!fresh) {
                pass.sawStale = true
                observer.cache(CacheEvent.StalePainted, key.name)
            } else {
                observer.cache(CacheEvent.Fresh, key.name)
            }
            return Result.success(entry.value as T)
        }
        val keyLock = lock.withLock { keyLocks.getOrPut(key) { Mutex() } }
        // Busy: another read of the same key is asking the database, and this one will take its answer
        val waited = keyLock.isLocked
        return keyLock.withLock {
            val cached = lock.withLock { entries[key]?.takeIf { isFresh(key, it) } }
            if (cached != null) {
                observer.cache(if (waited) CacheEvent.Shared else CacheEvent.Fresh, key.name)
                return@withLock Result.success(cached.value as T)
            }
            observer.cache(CacheEvent.Fetched, key.name)
            val startedAt = lock.withLock { generationOf(key) }
            val result = fetch()
            result.onSuccess { value ->
                // Stored with the generation the request started in: a write that landed meanwhile leaves it stale
                lock.withLock { entries[key] = Entry(value, timeSource.markNow(), startedAt) }
            }
            result
        }
    }

    /** The values in [scopes] become stale; they stay to be painted while the screen reads again. */
    suspend fun invalidate(scopes: Set<CacheScope>) {
        if (scopes.isEmpty()) return
        lock.withLock { scopes.forEach { generations[it] = (generations[it] ?: 0L) + 1 } }
        DataVersion.bump()
        _invalidations.tryEmit(Unit)
    }

    /** Every value becomes stale. */
    suspend fun invalidateAll() = invalidate(CacheScope.ALL)

    /** Forgets everything: another user signs in, or this one signs out. */
    suspend fun clear() {
        lock.withLock {
            CacheScope.entries.forEach { generations[it] = (generations[it] ?: 0L) + 1 }
            entries.clear()
        }
        DataVersion.bump()
        _invalidations.tryEmit(Unit)
    }

    private fun scopeOf(key: QueryKey): CacheScope = if (key.name in catalog) CacheScope.Catalog else CacheScope.Money

    private fun generationOf(key: QueryKey): Long = generations[scopeOf(key)] ?: 0L

    private fun isFresh(key: QueryKey, entry: Entry): Boolean =
        entry.generation == generationOf(key) &&
            entry.storedAt.elapsedNow() < (if (scopeOf(key) == CacheScope.Catalog) catalogMaxAge else maxAge)

    companion object {
        /** Decided 2026-11-18: a value is trusted for 30 s; writes and realtime changes invalidate it earlier. */
        val DEFAULT_MAX_AGE: Duration = 30.seconds

        /**
         * The group's catalog (plan de rendimiento, phase 1): what only changes when someone edits it, and every edit
         * reaches the cache at once (a write of this app, or a realtime notice of another member's). Five minutes spare
         * reading it again on every screen, and a new expense or transfer leaves it fresh ([CacheScope.Catalog]). Accounts and envelopes are not in it: their rows carry balances. Nor is
         * today's date or the current period, which change at midnight on their own.
         */
        val CATALOG_MAX_AGE: Duration = 5.minutes

        /** The reads that belong to the catalog, by the names `CachedRepositories.kt` gives them. */
        val CATALOG: Set<String> = setOf("groups", "group", "members", "tags", "legal.inForce", "appLinks.faq", "errorReports.enabled")
    }
}

/**
 * Marks a coroutine whose reads must come from [QueryCache] only. [sawStale] tells whether any of them was older than
 * the cache's limit or invalidated, so the caller knows it has to read again from the database.
 */
class CacheOnlyPass : AbstractCoroutineContextElement(CacheOnlyPass) {
    var sawStale: Boolean = false

    companion object Key : CoroutineContext.Key<CacheOnlyPass>
}

/**
 * Thrown by [QueryCache.get] in a [CacheOnlyPass] when a key has no value yet. It ends the pass (an `async` sibling
 * fails its scope with it, which rethrows it); repositories never see it, so it is never mapped to an AppError.
 */
class NotCachedException : IllegalStateException("Not cached yet")

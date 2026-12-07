package dev.lacruzjs.sobreio.data.debug

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToLong
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** How [dev.lacruzjs.sobreio.data.cache.QueryCache] answered one read. */
enum class CacheEvent {
    /** A value younger than the cache's limit: no request. */
    Fresh,

    /** Another screen was already asking the same thing: this read waited for its answer instead of a second request. */
    Shared,

    /** The cache-only pass painted a value that was old or invalidated; the database pass asks again. */
    StalePainted,

    /** The cache-only pass found nothing: the screen waits for the database. */
    Missing,

    /** Asked the database (the request itself is reported by the HTTP client). */
    Fetched,
}

/**
 * Sees what the app asks Supabase (plan de rendimiento, phase 0): every HTTP request, how the cache answered each read and
 * which screen is on display. [None] (the default, and every release build) does nothing.
 */
interface RequestObserver {
    fun request(target: String, status: Int, duration: Duration, bytes: Long?)
    fun cache(event: CacheEvent, name: String)
    fun screen(name: String)

    companion object None : RequestObserver {
        override fun request(target: String, status: Int, duration: Duration, bytes: Long?) = Unit
        override fun cache(event: CacheEvent, name: String) = Unit
        override fun screen(name: String) = Unit
    }
}

/**
 * The debug log behind [RequestObserver]: one line per request (`[sobreio.req]`, the duration, the status, what was asked
 * and the size of the answer) and, when the app has been quiet for [burstGap], one summary of that burst of activity: how
 * many requests and how long they took from the first to the last, the slowest one and what the cache answered.
 * Opening a screen is one burst, so the summary is that screen's cost. Only names are written, never arguments (ids,
 * search text) or answers.
 *
 * Events arrive from any thread; [scope] runs them one at a time.
 */
class RequestLog(
    private val scope: CoroutineScope = defaultScope(),
    private val write: (String) -> Unit = ::println,
    private val burstGap: Duration = 1.seconds,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : RequestObserver {

    private var screen: String? = null
    private var burst: Burst? = null
    private var idle: Job? = null

    private class Burst(val startedAt: TimeMark) {
        var lastAt: TimeMark = startedAt
        var requests = 0
        var failures = 0
        var cancelled = 0
        var bytes = 0L
        var slowest: Pair<String, Duration>? = null
        val cache = mutableMapOf<CacheEvent, Int>()
    }

    override fun request(target: String, status: Int, duration: Duration, bytes: Long?) = post {
        // The request started before it was reported: the burst starts then
        val current = burst ?: Burst(timeSource.markNow() - duration).also { burst = it }
        current.lastAt = timeSource.markNow()
        current.requests++
        when {
            status == CANCELLED -> current.cancelled++
            status == FAILED || status >= 400 -> current.failures++
        }
        current.bytes += bytes ?: 0
        if (duration > (current.slowest?.second ?: Duration.ZERO)) current.slowest = target to duration
        write("$PREFIX ${duration.inWholeMilliseconds.toString().padStart(5)} ms  ${statusText(status)}  $target${bytes?.let { "  ${sizeText(it)}" }.orEmpty()}")
        restartIdle()
    }

    override fun cache(event: CacheEvent, name: String) = post {
        val current = burst ?: Burst(timeSource.markNow()).also { burst = it }
        current.lastAt = timeSource.markNow()
        current.cache[event] = (current.cache[event] ?: 0) + 1
        restartIdle()
    }

    override fun screen(name: String) = post {
        if (name == screen) return@post
        // What the previous screen was still doing is its own cost
        flush()
        screen = name
        write("$PREFIX ▶ $name")
    }

    private fun post(block: () -> Unit) {
        scope.launch { block() }
    }

    private fun restartIdle() {
        idle?.cancel()
        idle = scope.launch {
            delay(burstGap)
            flush()
        }
    }

    private fun flush() {
        idle?.cancel()
        idle = null
        val done = burst ?: return
        burst = null
        write(summaryOf(screen, done))
    }

    private fun summaryOf(screen: String?, burst: Burst): String = buildString {
        append(PREFIX).append(" ── ").append(screen ?: "start").append(": ")
        // From the first request's start to the last event of the burst
        val wall = (burst.startedAt.elapsedNow() - burst.lastAt.elapsedNow()).coerceAtLeast(Duration.ZERO)
        append(burst.requests).append(if (burst.requests == 1) " request" else " requests")
        if (burst.requests > 0) {
            append(" in ").append(wall.inWholeMilliseconds).append(" ms, ").append(sizeText(burst.bytes))
            burst.slowest?.let { (target, duration) ->
                append(", slowest ").append(target).append(' ').append(duration.inWholeMilliseconds).append(" ms")
            }
        }
        if (burst.failures > 0) append(", ").append(burst.failures).append(" failed")
        if (burst.cancelled > 0) append(", ").append(burst.cancelled).append(" cancelled")
        if (burst.cache.isNotEmpty()) {
            append("; cache ")
            append(CacheEvent.entries.filter { it in burst.cache }.joinToString { "${burst.cache.getValue(it)} ${it.label}" })
        }
    }

    private val CacheEvent.label: String
        get() = when (this) {
            CacheEvent.Fresh -> "fresh"
            CacheEvent.Shared -> "shared"
            CacheEvent.StalePainted -> "painted stale"
            CacheEvent.Missing -> "missing"
            CacheEvent.Fetched -> "fetched"
        }

    companion object {
        const val PREFIX = "[sobreio.req]"

        /** The status of a request that ended without an answer from the server. */
        const val FAILED = 0

        /** The status of a request the app stopped waiting for: its screen loaded again or closed. Not a failure. */
        const val CANCELLED = -1

        @OptIn(ExperimentalCoroutinesApi::class)
        private fun defaultScope() = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))

        private fun statusText(status: Int) = when (status) {
            FAILED -> "ERR"
            CANCELLED -> "CANCEL"
            else -> status.toString()
        }

        internal fun sizeText(bytes: Long): String = when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "${((bytes / 1024.0) * 10).roundToLong() / 10.0} KB"
            else -> "${((bytes / (1024.0 * 1024.0)) * 10).roundToLong() / 10.0} MB"
        }
    }
}

/**
 * What one request to Supabase asked, by name only: `rpc search_movements`, `GET accounts`, `auth token`,
 * `function delete-account`. Ids, filters and search text in the query string are never part of it.
 */
fun describeRequest(method: String, path: String): String {
    val verb = method.uppercase()
    fun after(marker: String): String? = path.indexOf(marker).takeIf { it >= 0 }
        ?.let { path.substring(it + marker.length).trimEnd('/').substringBefore('/') }
    after("/rest/v1/rpc/")?.let { return "rpc $it" }
    after("/rest/v1/")?.let { return "$verb $it" }
    after("/auth/v1/")?.let { return "auth $it" }
    after("/functions/v1/")?.let { return "function $it" }
    return "$verb $path"
}

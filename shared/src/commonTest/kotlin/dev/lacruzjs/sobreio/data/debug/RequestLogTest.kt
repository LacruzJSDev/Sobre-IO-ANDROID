package dev.lacruzjs.sobreio.data.debug

import dev.lacruzjs.sobreio.data.cache.QueryCache
import dev.lacruzjs.sobreio.ui.loading.revalidate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class RequestLogTest {

    @Test
    fun aRequestIsNamedWithoutItsArguments() {
        assertEquals("rpc search_movements", describeRequest("POST", "/rest/v1/rpc/search_movements"))
        assertEquals("GET accounts", describeRequest("get", "/rest/v1/accounts"))
        assertEquals("PATCH transactions", describeRequest("PATCH", "/rest/v1/transactions/"))
        assertEquals("auth token", describeRequest("POST", "/auth/v1/token"))
        assertEquals("function delete-account", describeRequest("POST", "/functions/v1/delete-account"))
    }

    @Test
    fun sizesAreShort() {
        assertEquals("512 B", RequestLog.sizeText(512))
        assertEquals("12.3 KB", RequestLog.sizeText(12_595))
        assertEquals("1.5 MB", RequestLog.sizeText(1_572_864))
    }

    private fun TestScope.log(lines: MutableList<String>) =
        RequestLog(scope = backgroundScope, write = { lines += it }, burstGap = 1.seconds, timeSource = testScheduler.timeSource)

    @Test
    fun aQuietSecondClosesTheBurstWithItsSummary() = runTest {
        val lines = mutableListOf<String>()
        val log = log(lines)

        log.screen("AccountDetail")
        log.request("rpc account_forecast", 200, 300.milliseconds, 2_048)
        log.request("GET accounts", 200, 120.milliseconds, null)
        log.cache(CacheEvent.Fresh, "group")
        log.cache(CacheEvent.Fetched, "accounts")
        runCurrent()
        assertEquals(3, lines.size)
        assertTrue(lines[1].contains("rpc account_forecast") && lines[1].contains("2.0 KB"), lines[1])

        advanceTimeBy(1.1.seconds)
        runCurrent()

        val summary = lines.last()
        assertTrue(summary.startsWith("[sobreio.req] ── AccountDetail: 2 requests"), summary)
        assertTrue("slowest rpc account_forecast 300 ms" in summary, summary)
        assertTrue("cache 1 fresh, 1 fetched" in summary, summary)
    }

    @Test
    fun anotherScreenClosesTheBurstOfThePreviousOne() = runTest {
        val lines = mutableListOf<String>()
        val log = log(lines)

        log.screen("Groups")
        log.request("GET account_groups", 500, 80.milliseconds, null)
        log.screen("Group · Accounts")
        runCurrent()

        assertTrue(lines.any { it.startsWith("[sobreio.req] ── Groups: 1 request") && "1 failed" in it }, lines.joinToString("\n"))
        assertEquals("[sobreio.req] ▶ Group · Accounts", lines.last())
    }

    @Test
    fun aCancelledRequestIsNotAFailure() = runTest {
        val lines = mutableListOf<String>()
        val log = log(lines)

        log.screen("Group · Group")
        log.request("rpc group_today", RequestLog.CANCELLED, 190.milliseconds, null)
        log.request("rpc group_today", 200, 40.milliseconds, 12)
        advanceTimeBy(1.1.seconds)
        runCurrent()

        assertTrue(lines.any { "CANCEL  rpc group_today" in it }, lines.joinToString("\n"))
        val summary = lines.last()
        assertTrue("1 cancelled" in summary && "failed" !in summary, summary)
    }

    @Test
    fun theCacheReportsHowItAnswered() = runTest {
        val events = mutableListOf<Pair<CacheEvent, String>>()
        val observer = object : RequestObserver {
            override fun request(target: String, status: Int, duration: Duration, bytes: Long?) = Unit
            override fun cache(event: CacheEvent, name: String) { events += event to name }
            override fun screen(name: String) = Unit
        }
        val cache = QueryCache(observer = observer)
        var calls = 0
        suspend fun tags() = cache.get("tags", "g1") { calls++; Result.success(listOf("a")) }

        // Nothing in memory: the cache-only pass stops and the database pass fetches
        revalidate(onRefreshing = {}) { tags() }
        // In memory and fresh
        tags()
        // Stale: painted from memory, then fetched again
        cache.invalidateAll()
        revalidate(onRefreshing = {}) { tags() }

        assertEquals(
            listOf(
                CacheEvent.Missing to "tags", CacheEvent.Fetched to "tags", CacheEvent.Fresh to "tags",
                CacheEvent.StalePainted to "tags", CacheEvent.Fetched to "tags",
            ),
            events,
        )
        assertEquals(2, calls)
    }

    @Test
    fun aReadThatWaitsForTheSameRequestIsShared() = runTest {
        val events = mutableListOf<CacheEvent>()
        val observer = object : RequestObserver {
            override fun request(target: String, status: Int, duration: Duration, bytes: Long?) = Unit
            override fun cache(event: CacheEvent, name: String) { events += event }
            override fun screen(name: String) = Unit
        }
        val cache = QueryCache(observer = observer)
        val gate = CompletableDeferred<Unit>()
        val first = async { cache.get("tags", "g1") { gate.await(); Result.success(1) } }
        yield()
        val second = async { cache.get("tags", "g1") { Result.success(2) } }
        yield()
        gate.complete(Unit)
        assertEquals(1, first.await().getOrThrow())
        assertEquals(1, second.await().getOrThrow())

        assertEquals(listOf(CacheEvent.Fetched, CacheEvent.Shared), events)
    }
}

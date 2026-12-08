package dev.lacruzjs.sobreio.data.realtime

import dev.lacruzjs.sobreio.data.cache.CacheScope
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals

class ChangeNoticeScopeTest {

    @Test
    fun aNoticeOfTheLedgerReachesTheMoneyOnly() {
        val notice = buildJsonObject { put("table", "transactions"); put("op", "insert"); put("scope", "money") }
        assertEquals(setOf(CacheScope.Money), scopesOfNotice(notice))
    }

    @Test
    fun aNoticeOfTheCatalogReachesEverything() {
        val notice = buildJsonObject { put("table", "tags"); put("op", "update"); put("scope", "catalog") }
        assertEquals(CacheScope.ALL, scopesOfNotice(notice))
    }

    @Test
    fun aNoticeWithoutScopeOrUnknownReachesEverything() {
        assertEquals(CacheScope.ALL, scopesOfNotice(buildJsonObject { put("table", "transactions"); put("op", "insert") }))
        assertEquals(CacheScope.ALL, scopesOfNotice(buildJsonObject { put("scope", "something_new") }))
        assertEquals(CacheScope.ALL, scopesOfNotice(buildJsonObject { put("scope", JsonPrimitive(1)) }))
        assertEquals(CacheScope.ALL, scopesOfNotice(null))
    }
}

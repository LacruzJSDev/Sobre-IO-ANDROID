package dev.lacruzjs.sobreio.data.cache

import kotlin.test.Test
import kotlin.test.assertEquals

class CacheInvalidationTest {

    @Test
    fun readsChangeNothing() {
        assertEquals(CacheEffect.None, cacheEffectOf("GET", "/rest/v1/accounts"))
        assertEquals(CacheEffect.None, cacheEffectOf("HEAD", "/rest/v1/movements"))
        assertEquals(CacheEffect.None, cacheEffectOf("POST", "/rest/v1/rpc/envelopes_summary"))
        assertEquals(CacheEffect.None, cacheEffectOf("POST", "/rest/v1/rpc/search_movements"))
        // An error report writes, but to a table no screen reads (D-62)
        assertEquals(CacheEffect.None, cacheEffectOf("POST", "/rest/v1/rpc/report_client_errors"))
    }

    @Test
    fun aWriteToTheLedgerInvalidatesTheMoneyOnly() {
        assertEquals(CacheEffect.InvalidateMoney, cacheEffectOf("POST", "/rest/v1/rpc/create_transaction"))
        assertEquals(CacheEffect.InvalidateMoney, cacheEffectOf("POST", "/rest/v1/rpc/confirm_occurrence"))
        assertEquals(CacheEffect.InvalidateMoney, cacheEffectOf("POST", "/rest/v1/envelope_transfers"))
        assertEquals(CacheEffect.InvalidateMoney, cacheEffectOf("PATCH", "/rest/v1/transactions"))
        assertEquals(CacheEffect.InvalidateMoney, cacheEffectOf("DELETE", "/rest/v1/transaction_tags"))
    }

    @Test
    fun anyOtherWriteInvalidatesEverything() {
        assertEquals(CacheEffect.InvalidateAll, cacheEffectOf("POST", "/rest/v1/tags"))
        assertEquals(CacheEffect.InvalidateAll, cacheEffectOf("PATCH", "/rest/v1/account_groups"))
        assertEquals(CacheEffect.InvalidateAll, cacheEffectOf("PATCH", "/rest/v1/profiles"))
        assertEquals(CacheEffect.InvalidateAll, cacheEffectOf("POST", "/rest/v1/rpc/merge_tags"))
        assertEquals(CacheEffect.InvalidateAll, cacheEffectOf("POST", "/functions/v1/delete-account"))
    }

    @Test
    fun theBankImportReachesTheCatalogBecauseItCreatesTags() {
        assertEquals(CacheEffect.InvalidateAll, cacheEffectOf("POST", "/rest/v1/rpc/apply_bank_import"))
    }

    @Test
    fun anRpcNotKnownToReadIsTakenAsAWriteOfEverything() {
        assertEquals(CacheEffect.InvalidateAll, cacheEffectOf("POST", "/rest/v1/rpc/some_new_function"))
    }

    @Test
    fun changingUserClearsButARefreshKeeps() {
        assertEquals(CacheEffect.Clear, cacheEffectOf("POST", "/auth/v1/token", "grant_type=password"))
        assertEquals(CacheEffect.Clear, cacheEffectOf("POST", "/auth/v1/logout"))
        assertEquals(CacheEffect.Clear, cacheEffectOf("POST", "/auth/v1/verify"))
        assertEquals(CacheEffect.None, cacheEffectOf("POST", "/auth/v1/token", "grant_type=refresh_token"))
        assertEquals(CacheEffect.InvalidateAll, cacheEffectOf("PUT", "/auth/v1/user"))
    }
}

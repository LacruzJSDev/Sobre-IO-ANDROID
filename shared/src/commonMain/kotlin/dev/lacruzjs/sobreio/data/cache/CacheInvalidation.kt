package dev.lacruzjs.sobreio.data.cache

import io.ktor.client.plugins.api.createClientPlugin

/** What a request to Supabase does to [QueryCache]. */
enum class CacheEffect { None, InvalidateMoney, InvalidateAll, Clear }

/**
 * RPC functions that only read. Every other RPC writes and invalidates the cache. Forgetting a read here only costs an
 * extra request; a write can never be missed, because anything not listed invalidates.
 *
 * `materialize_through_today` writes, but only what the calendar already implies (targets and due dates up to today),
 * runs every time the Envelopes tab shows and is cached for 30 s itself: invalidating on it would empty the cache on
 * every tab change.
 */
internal val READ_ONLY_RPCS = setOf(
    "account_balance_at", "account_balance_series", "account_deletion_preview", "envelope_balance_at",
    "envelope_outlook", "error_reports_enabled", "export_my_data", "export_period", "legal_documents_in_force", "legal_status", "group_outlook", "match_pending", "account_forecast",
    "account_projection", "bank_import_preview", "commitment_funding_status", "compare_with_bank", "current_period",
    "envelope_progress", "envelopes_summary", "group_balance_projection", "group_balance_series", "group_free_projection", "group_period_flows",
    "history_start", "period_calendar",
    "group_today", "materialize_through_today", "pending_occurrences", "search_movements", "search_movements_by_envelope", "search_movements_by_period",
    "search_movements_summary",
    "tag_usage", "transfer_plan", "upcoming_occurrences",
)

/** Writes to tables no screen reads: error reports (D-62). They change nothing the cache holds. */
internal val CACHE_NEUTRAL_RPCS = setOf("report_client_errors")

/**
 * Writes that only touch the ledger ([CacheScope.Money]): movements, transfers, commitments and their due dates,
 * accounts, envelopes, periods and bank imports. None of them writes a group, a member or a tag (checked against the
 * function bodies, 2026-12-08). `apply_bank_import` is not here: it creates the tags a statement names. Anything not
 * listed reaches every scope, so forgetting a write here only costs an extra read of the catalog.
 */
internal val MONEY_ONLY_RPCS = setOf(
    "create_transaction", "create_account_transfer", "create_group_transfer", "void_group_transfer", "void_bank_import",
    "confirm_occurrence", "skip_occurrence", "create_commitment", "change_commitment", "create_linked_commitment",
    "change_linked_commitment", "archive_linked_commitment", "create_account", "change_account_scope",
)

/** Tables whose rows are the ledger: an insert, update or delete there reaches [CacheScope.Money] only. */
internal val MONEY_ONLY_TABLES = setOf(
    "transactions", "account_transfers", "envelope_transfers", "transaction_tags", "accounts", "envelopes",
    "commitments", "commitment_versions", "commitment_occurrences", "commitment_links", "group_transfers", "periods",
    "account_scope_changes", "bank_imports", "bank_import_rows",
)

/**
 * Pure rule behind [cacheInvalidationPlugin]. Reads (GET, HEAD and the RPCs in [READ_ONLY_RPCS]) change nothing.
 * Signing in, up or out clears it, so one user's figures are never shown to another; a token refresh keeps it.
 * Writes to the ledger ([MONEY_ONLY_RPCS], [MONEY_ONLY_TABLES]) invalidate [CacheScope.Money]; anything else (other
 * inserts, updates and RPCs, Edge Functions, the profile name) invalidates every scope.
 */
fun cacheEffectOf(method: String, path: String, query: String = ""): CacheEffect {
    val verb = method.uppercase()
    if (verb == "GET" || verb == "HEAD" || verb == "OPTIONS") return CacheEffect.None
    val authAt = path.indexOf("/auth/v1/")
    if (authAt >= 0) {
        val endpoint = path.substring(authAt + "/auth/v1/".length).trimEnd('/')
        return when {
            endpoint == "user" -> CacheEffect.InvalidateAll
            endpoint == "token" && "grant_type=refresh_token" in query -> CacheEffect.None
            else -> CacheEffect.Clear
        }
    }
    val rpcAt = path.indexOf("/rest/v1/rpc/")
    if (rpcAt >= 0) {
        val name = path.substring(rpcAt + "/rest/v1/rpc/".length).trimEnd('/')
        if (name in READ_ONLY_RPCS || name in CACHE_NEUTRAL_RPCS) return CacheEffect.None
        return if (name in MONEY_ONLY_RPCS) CacheEffect.InvalidateMoney else CacheEffect.InvalidateAll
    }
    val restAt = path.indexOf("/rest/v1/")
    if (restAt >= 0) {
        val table = path.substring(restAt + "/rest/v1/".length).trimEnd('/')
        if (table in MONEY_ONLY_TABLES) return CacheEffect.InvalidateMoney
    }
    return CacheEffect.InvalidateAll
}

/** Installed on the Supabase HTTP client: every answer to a write invalidates [cache] (even a refusal: harmless). */
fun cacheInvalidationPlugin(cache: QueryCache) = createClientPlugin("SobreioCacheInvalidation") {
    onResponse { response ->
        val request = response.call.request
        when (cacheEffectOf(request.method.value, request.url.encodedPath, request.url.encodedQuery)) {
            CacheEffect.None -> Unit
            CacheEffect.InvalidateMoney -> cache.invalidate(setOf(CacheScope.Money))
            CacheEffect.InvalidateAll -> cache.invalidateAll()
            CacheEffect.Clear -> cache.clear()
        }
    }
}

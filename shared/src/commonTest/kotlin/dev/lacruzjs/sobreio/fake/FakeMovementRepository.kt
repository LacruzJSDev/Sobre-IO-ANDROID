package dev.lacruzjs.sobreio.fake

import dev.lacruzjs.sobreio.domain.model.MovementReport
import dev.lacruzjs.sobreio.domain.model.MovementTotals
import dev.lacruzjs.sobreio.data.repository.MovementRepository
import kotlinx.coroutines.CompletableDeferred
import dev.lacruzjs.sobreio.domain.model.Movement
import dev.lacruzjs.sobreio.domain.model.MovementCursor
import dev.lacruzjs.sobreio.domain.model.MovementFilter
import dev.lacruzjs.sobreio.domain.model.MovementPage

/** One call of [FakeMovementRepository.search], to check what the ViewModel asked for. */
data class SearchCall(val filter: MovementFilter, val limit: Int, val after: MovementCursor?)

/**
 * Serves [all] in pages of the requested size, whatever the filter (the database filters, not the app), and records every
 * call. Voided movements leave [all].
 */
class FakeMovementRepository(var all: List<Movement> = emptyList()) : MovementRepository {

    val searches = mutableListOf<SearchCall>()
    val voided = mutableListOf<String>()
    val voidedGroupTransfers = mutableListOf<String>()

    var searchResult: Result<Unit> = Result.success(Unit)
    var voidResult: Result<Unit> = Result.success(Unit)

    /** When set, a void waits for it: the write is still on its way while the screen does something else. */
    var voidGate: CompletableDeferred<Unit>? = null

    /** When set, a search reads its rows at once but answers only when released: a slow read already in flight. */
    var searchGate: CompletableDeferred<Unit>? = null

    override suspend fun search(
        groupId: String,
        filter: MovementFilter,
        limit: Int,
        after: MovementCursor?,
    ): Result<MovementPage> {
        searches += SearchCall(filter, limit, after)
        searchResult.onFailure { return Result.failure(it) }
        // Like the database: in the list's order, the rows after the cursor's row, which may have been voided since
        val ordered = all.sortedWith(compareByDescending<Movement> { it.date }.thenByDescending { it.createdAt }.thenBy { it.id })
        val rest = if (after == null) ordered else ordered.filter { it.comesAfter(after) }
        searchGate?.await()
        return Result.success(MovementPage(rest.take(limit), hasMore = rest.size > limit))
    }

    override suspend fun voidMovement(movement: Movement): Result<Unit> {
        voidGate?.await()
        voided += movement.id
        voidResult.onSuccess { all = all.filter { it.id != movement.id } }
        return voidResult
    }

    override suspend fun voidGroupTransfer(movement: Movement): Result<Unit> {
        voidedGroupTransfers += movement.id
        voidResult.onSuccess { all = all.filter { it.id != movement.id } }
        return voidResult
    }

    var totals = MovementTotals(0, 0, 0, 0)
    var report = MovementReport(emptyList(), emptyList())
    var totalsFilters = mutableListOf<MovementFilter>()

    override suspend fun getTotals(groupId: String, filter: MovementFilter): Result<MovementTotals> {
        totalsFilters += filter
        return Result.success(totals)
    }

    override suspend fun getReport(groupId: String, filter: MovementFilter): Result<MovementReport> = Result.success(report)
}

/** Whether the row follows [cursor] in the list's order: newest date, then newest creation, then id ascending. */
private fun Movement.comesAfter(cursor: MovementCursor): Boolean = when {
    date != cursor.date -> date < cursor.date
    createdAt != cursor.createdAt -> createdAt < cursor.createdAt
    else -> id > cursor.id
}

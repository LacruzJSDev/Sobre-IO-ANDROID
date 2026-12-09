package dev.lacruzjs.sobreio.data.repository

import dev.lacruzjs.sobreio.domain.model.MovementReport
import dev.lacruzjs.sobreio.domain.model.MovementTotals
import dev.lacruzjs.sobreio.domain.model.Movement
import dev.lacruzjs.sobreio.domain.model.MovementCursor
import dev.lacruzjs.sobreio.domain.model.MovementFilter
import dev.lacruzjs.sobreio.domain.model.MovementPage

/**
 * The group's ledger as the Movements screen reads it. Filtering, ordering and paging are done by the database
 * (`search_movements`); nothing is summed here. Failures are [dev.lacruzjs.sobreio.domain.error.AppError]s.
 */
interface MovementRepository {

    /**
     * One page of the rows that match [filter], newest first, starting right after the row [after] points to (the first
     * page when null): a row added or voided meanwhile does not shift the next pages. [MovementPage.hasMore] says whether
     * more rows follow (it asks for one row more than [limit]; the total is `search_movements_summary`'s, see [getTotals]).
     * With no account in the filter an account transfer appears once; with one, from that account's side.
     */
    suspend fun search(
        groupId: String,
        filter: MovementFilter,
        limit: Int,
        after: MovementCursor?,
    ): Result<MovementPage>

    /**
     * Voids the movement (`voided_at`) in the table it lives in. The ledger is never deleted. A row already voided
     * (by this user a moment ago, or by another member) counts as done; fails with FZ016 when row level security hides it.
     */
    suspend fun voidMovement(movement: Movement): Result<Unit>

    /**
     * Voids the contribution between groups that [movement] (either leg) belongs to: `void_group_transfer` voids both
     * legs and the link at once. Fails with FZ016 when the caller cannot see the link (not a member of both groups) and
     * succeeds when it is already voided (the goal is met).
     */
    suspend fun voidGroupTransfer(movement: Movement): Result<Unit>

    /** The database's totals of the rows [filter] picks (`search_movements_summary`, D-54). */
    suspend fun getTotals(groupId: String, filter: MovementFilter): Result<MovementTotals>

    /** The same totals per period and per envelope (`search_movements_by_period`, `search_movements_by_envelope`). */
    suspend fun getReport(groupId: String, filter: MovementFilter): Result<MovementReport>
}

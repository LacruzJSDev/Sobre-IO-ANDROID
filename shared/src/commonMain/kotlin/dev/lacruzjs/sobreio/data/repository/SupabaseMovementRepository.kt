package dev.lacruzjs.sobreio.data.repository

import kotlinx.serialization.SerialName
import dev.lacruzjs.sobreio.domain.model.EnvelopeTotals
import dev.lacruzjs.sobreio.domain.model.PeriodTotals
import dev.lacruzjs.sobreio.domain.model.MovementReport
import dev.lacruzjs.sobreio.domain.model.MovementTotals
import dev.lacruzjs.sobreio.data.remote.dto.MovementSearchDto
import dev.lacruzjs.sobreio.data.remote.mapper.searchParams
import dev.lacruzjs.sobreio.data.remote.mapper.toDomain
import dev.lacruzjs.sobreio.data.remote.safeCall
import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.domain.model.Movement
import dev.lacruzjs.sobreio.domain.model.MovementCursor
import dev.lacruzjs.sobreio.domain.model.MovementFilter
import dev.lacruzjs.sobreio.domain.model.MovementPage
import dev.lacruzjs.sobreio.domain.model.MovementSource
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Clock

/**
 * Reads the ledger through `search_movements`, and voids rows with an update of
 * `voided_at`, which row level security allows to every member of the group.
 */
class SupabaseMovementRepository(client: SupabaseClient) : MovementRepository {

    private val postgrest = client.postgrest

    override suspend fun search(
        groupId: String,
        filter: MovementFilter,
        limit: Int,
        after: MovementCursor?,
    ): Result<MovementPage> = safeCall {
        // One row more than the page says whether another page follows, without counting the whole filter
        val rows = postgrest.rpc("search_movements", searchParams(groupId, filter, limit + 1, after))
            .decodeList<MovementSearchDto>()
        MovementPage(rows.take(limit).map { it.toDomain() }, hasMore = rows.size > limit)
    }

    override suspend fun getTotals(groupId: String, filter: MovementFilter): Result<MovementTotals> = safeCall {
        postgrest.rpc("search_movements_summary", searchParams(groupId, filter))
            .decodeList<TotalsDto>()
            .firstOrNull()
            ?.let { MovementTotals(it.inflow, it.outflow, it.net, it.movements) }
            ?: MovementTotals(0, 0, 0, 0)
    }

    override suspend fun getReport(groupId: String, filter: MovementFilter): Result<MovementReport> = safeCall {
        val periods = postgrest.rpc("search_movements_by_period", searchParams(groupId, filter))
            .decodeList<PeriodTotalsDto>()
            .map { PeriodTotals(LocalDate.parse(it.start), LocalDate.parse(it.end), it.inflow, it.outflow, it.movements) }
        val envelopes = postgrest.rpc("search_movements_by_envelope", searchParams(groupId, filter))
            .decodeList<EnvelopeTotalsDto>()
            .map { EnvelopeTotals(it.envelopeId, it.inflow, it.outflow, it.movements) }
        MovementReport(periods, envelopes)
    }

    @Serializable
    private data class TotalsDto(val inflow: Long = 0, val outflow: Long = 0, val net: Long = 0, val movements: Long = 0)

    @Serializable
    private data class PeriodTotalsDto(
        @SerialName("period_start") val start: String,
        @SerialName("period_end") val end: String,
        val inflow: Long = 0,
        val outflow: Long = 0,
        val movements: Long = 0,
    )

    @Serializable
    private data class EnvelopeTotalsDto(
        @SerialName("envelope_id") val envelopeId: String,
        val inflow: Long = 0,
        val outflow: Long = 0,
        val movements: Long = 0,
    )

    override suspend fun voidMovement(movement: Movement): Result<Unit> = voidOnce {
        val table = when (movement.source) {
            MovementSource.Transaction -> "transactions"
            MovementSource.AccountTransfer -> "account_transfers"
        }
        val updated = postgrest.from(table)
            .update({ set("voided_at", Clock.System.now().toString()) }) {
                select(Columns.list("id"))
                filter { eq("id", movement.id) }
            }
            .decodeList<IdDto>()
        // Row level security hides a row from an update that is not allowed: no error, no row
        if (updated.isEmpty()) throw AppError.BusinessRule("FZ016")
    }

    override suspend fun voidGroupTransfer(movement: Movement): Result<Unit> = voidOnce {
        // The leg is a transaction; the link that pairs it is what the RPC voids. RLS shows the link only to members
        // of both groups, so an empty answer is the database saying no.
        val linkId = postgrest.from("group_transfers")
            .select(Columns.list("id")) {
                filter {
                    or {
                        eq("out_transaction_id", movement.id)
                        eq("in_transaction_id", movement.id)
                    }
                }
                limit(1)
            }
            .decodeList<IdDto>()
            .firstOrNull()
            ?.id
            ?: throw AppError.BusinessRule("FZ016")
        postgrest.rpc("void_group_transfer", buildJsonObject { put("p_link_id", linkId) })
    }

    @Serializable
    private data class IdDto(val id: String)
}

/**
 * A void whose row is already voided is done, not a failure: the database refuses to change a voided row (FZ005), and
 * the screen would otherwise put back a row that is gone (a delete committed twice, or voided by another member).
 */
internal suspend fun voidOnce(block: suspend () -> Unit): Result<Unit> =
    safeCall { block() }.alreadyVoidedIsDone()

internal fun Result<Unit>.alreadyVoidedIsDone(): Result<Unit> =
    recoverCatching { error -> if (error is AppError.BusinessRule && error.code == "FZ005") Unit else throw error }


package dev.lacruzjs.sobreio.data.repository

import dev.lacruzjs.sobreio.data.remote.dto.DetailTransactionDto
import dev.lacruzjs.sobreio.data.remote.dto.DetailTransferDto
import dev.lacruzjs.sobreio.data.remote.dto.ImportLinkDto
import dev.lacruzjs.sobreio.data.remote.dto.ImportRowDto
import dev.lacruzjs.sobreio.data.remote.dto.NameRowDto
import dev.lacruzjs.sobreio.data.remote.dto.OccurrenceLinkDto
import dev.lacruzjs.sobreio.data.remote.dto.TagLinkDto
import dev.lacruzjs.sobreio.data.remote.mapper.toMovementKind
import dev.lacruzjs.sobreio.data.remote.safeCall
import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.domain.model.Movement
import dev.lacruzjs.sobreio.domain.model.MovementWithOrigin
import dev.lacruzjs.sobreio.domain.model.MovementKind
import dev.lacruzjs.sobreio.domain.model.MovementOrigin
import dev.lacruzjs.sobreio.domain.model.MovementSource
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.datetime.LocalDate

/**
 * Reads one movement from its own table, its tags and the commitment due date or bank import row that points at it.
 * The origin is a bonus: when it cannot be read the movement is shown without it.
 */
class SupabaseMovementDetailRepository(client: SupabaseClient) : MovementDetailRepository {

    private val postgrest = client.postgrest

    override suspend fun getDetail(id: String, source: MovementSource): Result<MovementWithOrigin> = safeCall {
        when (source) {
            MovementSource.Transaction -> transaction(id)
            MovementSource.AccountTransfer -> transfer(id)
        }
    }

    private suspend fun transaction(id: String): MovementWithOrigin = coroutineScope {
        val row = async {
            postgrest.from("transactions")
                .select(Columns.raw("id,account_id,envelope_id,kind,amount,date,notes,created_by,created_at,voided_at")) {
                    filter { eq("id", id) }
                }
                .decodeList<DetailTransactionDto>()
                .firstOrNull()
                ?.takeIf { it.voidedAt == null }
                ?: throw AppError.NotFound
        }
        val tags = async {
            postgrest.from("transaction_tags")
                .select(Columns.list("tag_id")) { filter { eq("transaction_id", id) } }
                .decodeList<TagLinkDto>().map { it.tagId }.sorted()
        }
        val origin = async { origin("transaction_id", id) }
        val dto = row.await()
        MovementWithOrigin(
            movement = Movement(
                id = dto.id,
                source = MovementSource.Transaction,
                accountId = dto.accountId,
                counterAccountId = null,
                envelopeId = dto.envelopeId,
                kind = dto.kind.toMovementKind(),
                amountCents = dto.amount,
                date = LocalDate.parse(dto.date),
                notes = dto.notes?.takeIf { it.isNotBlank() },
                createdBy = dto.createdBy,
                createdAt = dto.createdAt,
                tagIds = tags.await(),
            ),
            origin = origin.await(),
        )
    }

    private suspend fun transfer(id: String): MovementWithOrigin = coroutineScope {
        val dto = postgrest.from("account_transfers")
            .select(Columns.raw("id,from_account_id,to_account_id,amount,date,notes,created_by,created_at,voided_at")) {
                filter { eq("id", id) }
            }
            .decodeList<DetailTransferDto>()
            .firstOrNull()
            ?.takeIf { it.voidedAt == null }
            ?: throw AppError.NotFound
        // As the group ledger sends it: the source's side, negative
        MovementWithOrigin(
            movement = Movement(
                id = dto.id,
                source = MovementSource.AccountTransfer,
                accountId = dto.fromAccountId,
                counterAccountId = dto.toAccountId,
                envelopeId = null,
                kind = MovementKind.TransferOut,
                amountCents = -dto.amount,
                date = LocalDate.parse(dto.date),
                notes = dto.notes?.takeIf { it.isNotBlank() },
                createdBy = dto.createdBy,
                createdAt = dto.createdAt,
            ),
            origin = origin("transfer_id", id),
        )
    }

    /** The commitment whose due date this row settled, else the bank import that created or confirmed it. */
    private suspend fun origin(column: String, id: String): MovementOrigin? = runCatching {
        val commitmentId = postgrest.from("commitment_occurrences")
            .select(Columns.list("commitment_id")) { filter { eq(column, id) } }
            .decodeList<OccurrenceLinkDto>().firstOrNull()?.commitmentId
        if (commitmentId != null) {
            val name = postgrest.from("commitments")
                .select(Columns.list("name")) { filter { eq("id", commitmentId) } }
                .decodeList<NameRowDto>().firstOrNull()?.name
            if (name != null) return@runCatching MovementOrigin.Commitment(commitmentId, name)
        }
        val importId = postgrest.from("bank_import_rows")
            .select(Columns.list("import_id")) {
                filter {
                    eq(column, id)
                    exact("voided_at", null)
                }
            }
            .decodeList<ImportLinkDto>().firstOrNull()?.importId ?: return@runCatching null
        val import = postgrest.from("bank_imports")
            .select(Columns.list("file_name", "tag_id")) { filter { eq("id", importId) } }
            .decodeList<ImportRowDto>().firstOrNull()
        MovementOrigin.BankImport(importId, import?.fileName, import?.tagId)
    }.getOrNull()
}

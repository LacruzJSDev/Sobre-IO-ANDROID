package dev.lacruzjs.sobreio.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The columns of `transactions` that the form edits. */
@Serializable
internal data class TransactionRowDto(
    val id: String,
    @SerialName("group_id") val groupId: String,
    @SerialName("account_id") val accountId: String,
    @SerialName("envelope_id") val envelopeId: String,
    val kind: String,
    val amount: Long,
    val date: String,
    val notes: String? = null,
    @SerialName("voided_at") val voidedAt: String? = null,
)

/** The columns of `account_transfers` that the form edits. */
@Serializable
internal data class TransferRowDto(
    val id: String,
    @SerialName("group_id") val groupId: String,
    @SerialName("from_account_id") val fromAccountId: String,
    @SerialName("to_account_id") val toAccountId: String,
    val amount: Long,
    val date: String,
    val notes: String? = null,
    @SerialName("voided_at") val voidedAt: String? = null,
)

@Serializable
internal data class TagLinkDto(@SerialName("tag_id") val tagId: String)

@Serializable
internal data class IdRowDto(val id: String)

/** What the movement detail reads of `transactions`: every kind (adjustments and contribution legs too). */
@Serializable
internal data class DetailTransactionDto(
    val id: String,
    @SerialName("account_id") val accountId: String,
    @SerialName("envelope_id") val envelopeId: String? = null,
    val kind: String,
    val amount: Long,
    val date: String,
    val notes: String? = null,
    @SerialName("created_by") val createdBy: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("voided_at") val voidedAt: String? = null,
)

/** What the movement detail reads of `account_transfers`. */
@Serializable
internal data class DetailTransferDto(
    val id: String,
    @SerialName("from_account_id") val fromAccountId: String,
    @SerialName("to_account_id") val toAccountId: String,
    val amount: Long,
    val date: String,
    val notes: String? = null,
    @SerialName("created_by") val createdBy: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("voided_at") val voidedAt: String? = null,
)

@Serializable
internal data class OccurrenceLinkDto(@SerialName("commitment_id") val commitmentId: String)

@Serializable
internal data class NameRowDto(val name: String)

@Serializable
internal data class ImportLinkDto(@SerialName("import_id") val importId: String)

@Serializable
internal data class ImportRowDto(
    @SerialName("file_name") val fileName: String? = null,
    @SerialName("tag_id") val tagId: String? = null,
)

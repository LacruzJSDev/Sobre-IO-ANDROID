package dev.lacruzjs.sobreio.ui.movementdetail

import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.domain.model.Account
import dev.lacruzjs.sobreio.domain.model.Envelope
import dev.lacruzjs.sobreio.domain.model.Movement
import dev.lacruzjs.sobreio.domain.model.MovementOrigin
import dev.lacruzjs.sobreio.domain.model.Tag
import dev.lacruzjs.sobreio.domain.model.MovementKind

data class MovementDetailUiState(
    /** True until the first load ends; later refreshes keep showing the content. */
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: AppError? = null,
    val movement: Movement? = null,
    val currencyCode: String = "EUR",
    val account: Account? = null,
    /** The other account of an account transfer. */
    val counterAccount: Account? = null,
    val envelope: Envelope? = null,
    val tags: List<Tag> = emptyList(),
    /** Display name of who entered it; null when unknown or a former member. */
    val authorName: String? = null,
    val origin: MovementOrigin? = null,
    /** The group is live: an archived group or one pending deletion is read only. */
    val canEditGroup: Boolean = false,
) {
    /** ✎: expenses, incomes and account transfers (adjustments and contribution legs have no form). */
    val canEdit: Boolean get() = canEditGroup && movement?.canEdit == true

    /** The new-movement form can start from expenses, incomes and account transfers, not from the rest. */
    val canDuplicate: Boolean get() = canEdit && movement?.kind != MovementKind.TransferIn

    val canDelete: Boolean get() = canEditGroup && movement?.canDelete == true

    /** An account transfer is one figure in the group ledger: shown unsigned. */
    val isTransfer: Boolean get() = movement?.isAccountTransfer == true
}

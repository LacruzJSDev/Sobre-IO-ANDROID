package dev.lacruzjs.sobreio.ui.accountdetail

import dev.lacruzjs.sobreio.domain.model.Movement
import dev.lacruzjs.sobreio.domain.model.AccountMovement
import dev.lacruzjs.sobreio.domain.model.AheadRange
import dev.lacruzjs.sobreio.domain.model.PastRange
import kotlinx.datetime.LocalDate

sealed interface AccountDetailEvent {
    /** Load everything; sent each time the screen is shown (also when coming back from the edit form). */
    data object Refresh : AccountDetailEvent

    /** A day chosen in "Balance on": the database says what the account held at the end of it. */
    data class BalanceDaySelected(val day: LocalDate) : AccountDetailEvent

    /** Try again after a failed load. */
    data object Retry : AccountDetailEvent

    /** The tab is kept by the Route (it survives rotation), like the group's tabs. */
    data class TabSelected(val tab: AccountDetailTab) : AccountDetailEvent

    /** The zoomed balance chart's chips: how far back and how far ahead it looks (D-59). */
    data class RangeSelected(val range: PastRange) : AccountDetailEvent
    data class AheadRangeSelected(val range: AheadRange) : AccountDetailEvent

    /** Navigation, handled by the Route: the ViewModel ignores them. */
    data object BackClicked : AccountDetailEvent
    data object EditClicked : AccountDetailEvent
    data object SeeAllClicked : AccountDetailEvent

    /** A latest movement was tapped: the Route opens its detail. */
    data class MovementClicked(val movement: AccountMovement) : AccountDetailEvent

    /** A movement deleted from its detail screen, which closed: this screen hides it and shows the Undo. */
    data class DeleteRequested(val movement: Movement) : AccountDetailEvent

    data object CompareClicked : AccountDetailEvent

    /** Handled by the Route: opens the bank import (D-52). */
    data object BankImportClicked : AccountDetailEvent
    data object CompareDismissed : AccountDetailEvent
    data class BankBalanceChanged(val value: String) : AccountDetailEvent
    data class BankSignChanged(val negative: Boolean) : AccountDetailEvent
    data object AdjustClicked : AccountDetailEvent

    data object UndoClicked : AccountDetailEvent
    data object UndoExpired : AccountDetailEvent
}

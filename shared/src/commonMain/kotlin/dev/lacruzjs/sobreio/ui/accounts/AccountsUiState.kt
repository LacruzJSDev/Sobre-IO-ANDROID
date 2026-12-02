package dev.lacruzjs.sobreio.ui.accounts

import kotlinx.datetime.LocalDate
import dev.lacruzjs.sobreio.domain.model.DueOccurrence
import dev.lacruzjs.sobreio.domain.model.TransferSuggestion
import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.domain.model.Account
import dev.lacruzjs.sobreio.domain.model.AccountForecast
import dev.lacruzjs.sobreio.domain.model.AheadRange
import dev.lacruzjs.sobreio.domain.model.BalancePoint
import dev.lacruzjs.sobreio.domain.model.ChartWindow
import dev.lacruzjs.sobreio.domain.model.PastRange
import dev.lacruzjs.sobreio.domain.model.Member
import dev.lacruzjs.sobreio.domain.model.hasSeveralMembers
import dev.lacruzjs.sobreio.ui.undo.UndoMessage

data class AccountsUiState(
    /** The live accounts, ordered by name. */
    val accounts: List<Account> = emptyList(),
    /** The archived accounts, ordered by name: the collapsed "Archived" section at the end of the list. */
    val archivedAccounts: List<Account> = emptyList(),
    /** Total of the group's accounts, as the database computes it. */
    val totalCents: Long = 0,
    /** Money in the accounts that share it into the envelopes, as the database computes it. */
    val inEnvelopesCents: Long = 0,
    /** Money in the accounts outside the envelopes, as the database computes it. */
    val outsideCents: Long = 0,
    /**
     * `group_balance_series`: the group's total balance from [ChartWindow.from] to today, oldest first; empty until it
     * loads. It starts at the first movement when that is later than [pastRange] (D-59).
     */
    val balanceSeries: List<BalancePoint> = emptyList(),
    /** `group_balance_projection`: where the total is heading from today to the end of [aheadRange]; empty if unread. */
    val balanceProjection: List<BalancePoint> = emptyList(),
    /** How far back and ahead the hero chart looks; the zoomed chart's chips change them. */
    val pastRange: PastRange = PastRange.ThreeMonths,
    val aheadRange: AheadRange = AheadRange.ThreePeriods,
    /** The group's today and the first day of each period inside the chart, for its dotted lines. */
    val today: LocalDate? = null,
    val periodStarts: List<LocalDate> = emptyList(),
    /** A new range of the chart is on its way: the old one stays, faded. */
    val isChartLoading: Boolean = false,
    /** `account_forecast` by account id: each live row's projected balance at the end of the period and its shortfall. */
    val forecasts: Map<String, AccountForecast> = emptyMap(),
    /** `transfer_plan`: moves between accounts so none goes below zero before the end of the period. */
    val plan: List<TransferSuggestion> = emptyList(),
    /** `upcoming_occurrences` from tomorrow to the end of the period, by date (the wide layout's left column). */
    val upcoming: List<DueOccurrence> = emptyList(),
    /** Last day of the current period, for the "until" of the upcoming section. */
    val periodEnd: LocalDate? = null,
    /** Any member of a live group: the plan's "Transfer" buttons. */
    val canRecord: Boolean = false,
    /** The active members: holder names are shown only when there are several. */
    val members: List<Member> = emptyList(),
    /** Set by [AccountsEvent.GroupLoaded]; money is formatted with it. */
    val currencyCode: String = "EUR",
    /** Owner or admin: they can create, edit, delete and reopen (the Route shows the "+" and the swipe). Members only read. */
    val canEdit: Boolean = false,
    /** True until the first load ends (a skeleton); later refreshes keep showing the list. */
    val isLoading: Boolean = true,
    /** Reading again from the database with the list on screen: the thin bar under the header. */
    val isRefreshing: Boolean = false,
    /** Failure of loading the list. */
    val error: AppError? = null,
    /** Failure of deleting, reopening or undoing, shown above the list. */
    val actionError: AppError? = null,
    /** Snackbar for the last delete or reopen. */
    val undoMessage: UndoMessage? = null,
) {
    /** Accounts whose money is distributed among the envelopes. */
    val inEnvelopes: List<Account> get() = accounts.filter { it.inEnvelopes }

    /** Accounts whose money is never distributed (savings, investments). */
    val outsideEnvelopes: List<Account> get() = accounts.filterNot { it.inEnvelopes }

    val hasSeveralMembers: Boolean get() = members.hasSeveralMembers()

    /** Name of the holder of [account], or null for a joint account, when the group has one holder to tell apart. */
    fun holderName(account: Account): String? {
        if (!hasSeveralMembers) return null
        return members.firstOrNull { it.userId == account.ownerUserId }?.displayName
    }
}

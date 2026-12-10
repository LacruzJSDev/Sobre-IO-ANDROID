package dev.lacruzjs.sobreio.ui.groupsummary

import dev.lacruzjs.sobreio.data.repository.CalendarRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.lacruzjs.sobreio.data.repository.AccountDetailRepository
import dev.lacruzjs.sobreio.data.repository.AccountRepository
import dev.lacruzjs.sobreio.data.repository.EnvelopeRepository
import dev.lacruzjs.sobreio.data.repository.GroupSummaryRepository
import dev.lacruzjs.sobreio.domain.error.asAppError
import dev.lacruzjs.sobreio.domain.model.Account
import dev.lacruzjs.sobreio.domain.model.AccountShortfall
import dev.lacruzjs.sobreio.domain.model.BoundaryCrossing
import dev.lacruzjs.sobreio.domain.model.DueOccurrence
import dev.lacruzjs.sobreio.domain.model.FreePoint
import dev.lacruzjs.sobreio.domain.model.Envelope
import dev.lacruzjs.sobreio.domain.model.EnvelopeProgress
import dev.lacruzjs.sobreio.domain.model.GroupOutlook
import dev.lacruzjs.sobreio.domain.model.GroupWarning
import dev.lacruzjs.sobreio.domain.model.NEXT_DUE_WINDOW_DAYS
import dev.lacruzjs.sobreio.domain.model.PaymentState
import dev.lacruzjs.sobreio.domain.model.ProgressState
import dev.lacruzjs.sobreio.domain.model.SpendingPace
import dev.lacruzjs.sobreio.domain.model.TransferHint
import dev.lacruzjs.sobreio.domain.model.TransferSuggestion
import dev.lacruzjs.sobreio.domain.model.shortfallDate
import dev.lacruzjs.sobreio.ui.undo.PendingUndoCommits
import dev.lacruzjs.sobreio.ui.loading.ScreenLoad
import dev.lacruzjs.sobreio.ui.loading.revalidate
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.math.abs

/**
 * The Group tab: the money really free today and at the end of the period with its projection, the next due dates with
 * the count of the ones to review (both handled in the review screen), the warnings, where the period's money went and the
 * money in and out by period. Every figure comes from the database; the app only joins names, signs due items and picks rows.
 */
class GroupSummaryViewModel(
    private val groupId: String,
    private val summary: GroupSummaryRepository,
    private val detail: AccountDetailRepository,
    private val accounts: AccountRepository,
    private val envelopes: EnvelopeRepository,
    private val calendar: CalendarRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(GroupSummaryUiState())
    val state: StateFlow<GroupSummaryUiState> = _state.asStateFlow()

    private val loads = ScreenLoad(viewModelScope)

    fun onEvent(event: GroupSummaryEvent) {
        when (event) {
            is GroupSummaryEvent.GroupLoaded ->
                _state.update { it.copy(currencyCode = event.currencyCode, canRecord = event.canRecord) }
            GroupSummaryEvent.Refresh -> load()
            GroupSummaryEvent.RefreshPending -> refreshPending()
            // Handled by the Route, which navigates
            GroupSummaryEvent.ReviewClicked,
            GroupSummaryEvent.ProjectionClicked,
            is GroupSummaryEvent.WarningClicked,
            is GroupSummaryEvent.TransferClicked,
            -> Unit
        }
    }

    init {
        // Painted from the cache before the first frame when the group was seen recently; read when it was not
        load()
    }

    private fun load() {
        loads.start {
            // A delete made final as the previous screen closed is written before reading
            PendingUndoCommits.await()
            revalidate(onRefreshing = { refreshing -> _state.update { it.copy(isRefreshing = refreshing) } }) { read() }
        }
    }

    /**
     * Everything the tab shows is read at once and painted (the hero, the "To do" items, the next movements); the next
     * movements ask as soon as today's date is in, not after the rest. Spending per envelope and the flows of the last
     * periods are no longer here: the Movements report has them.
     */
    private suspend fun read() {
        val top = coroutineScope {
            val todayD = async { calendar.getToday(groupId) }
            val upcomingD = async { todayD.await().map { day -> readUpcoming(day) } }
            val outlookD = async { summary.getOutlook(groupId) }
            val pendingD = async { summary.getPending(groupId) }
            val accountsD = async { accounts.getAccounts(groupId) }
            val envelopesD = async { envelopes.getEnvelopes(groupId) }
            val progressD = async { envelopes.getProgress(groupId) }
            val shortfallsD = async { summary.getShortfalls(groupId) }
            val projectionD = async { readProjection() }
            val planD = async { summary.getTransferPlan(groupId) }
            TopReads(
                todayD.await(), outlookD.await(), pendingD.await(), accountsD.await(), envelopesD.await(),
                progressD.await(), shortfallsD.await(), projectionD.await(), planD.await(), upcomingD.await(),
            )
        }
        val failure = top.today.exceptionOrNull() ?: top.outlook.exceptionOrNull() ?: top.pending.exceptionOrNull()
            ?: top.accounts.exceptionOrNull() ?: top.envelopes.exceptionOrNull()
        if (failure != null) {
            _state.update {
                if (it.outlook == null) it.copy(isLoading = false, error = failure.asAppError())
                else it.copy(isLoading = false, actionError = failure.asAppError())
            }
            return
        }
        val day = top.today.getOrThrow()
        val outlook = top.outlook.getOrThrow()
        val accountList = top.accounts.getOrThrow()
        val envelopeList = top.envelopes.getOrThrow()
        // Everything below is secondary: a failure leaves that card out instead of the whole tab
        val warnings = buildWarnings(outlook, accountList, envelopeList, top.progress.getOrDefault(emptyList()), top.shortfalls.getOrDefault(emptyList()), top.plan.getOrDefault(emptyList()))
        _state.update {
            it.copy(
                outlook = outlook,
                today = day,
                // Only the footer's lowest day: if it cannot be read, the last one stays
                freeProjection = top.projection.getOrNull() ?: it.freeProjection,
                pending = top.pending.getOrThrow().filter { o -> o.isReviewable },
                upcoming = top.upcoming.getOrDefault(emptyList()),
                warnings = warnings,
                isLoading = false,
                error = null,
                actionError = null,
            )
        }
    }

    /** The reviewable due dates from tomorrow on, the first few: the "Next movements" section. */
    private suspend fun readUpcoming(day: LocalDate): List<DueOccurrence> =
        summary.getUpcoming(groupId, day.plus(1, DateTimeUnit.DAY), day.plus(NEXT_DUE_WINDOW_DAYS, DateTimeUnit.DAY))
            .getOrDefault(emptyList())
            .filter { o -> o.isReviewable }
            .sortedWith(compareBy({ o -> o.dueDate }, { o -> o.name.lowercase() }))
            .take(GroupSummaryUiState.MAX_NEXT_MOVEMENTS)

    /**
     * Only the due dates to review, for the Group tab's badge while another tab is on display: the rest of the tab is
     * read when it is shown again (plan de rendimiento, phase 3.1).
     */
    private fun refreshPending() {
        viewModelScope.launch {
            summary.getPending(groupId).onSuccess { list ->
                _state.update { it.copy(pending = list.filter { o -> o.isReviewable }) }
            }
        }
    }

    /** `group_free_projection` up to the end of the current period (the database's default). */
    private suspend fun readProjection(): Result<List<FreePoint>> =
        summary.getFreeProjection(groupId).map { it.sortedBy { p -> p.day } }

    private suspend fun buildWarnings(
        outlook: GroupOutlook,
        accountList: List<Account>,
        envelopeList: List<Envelope>,
        progress: List<EnvelopeProgress>,
        shortfalls: List<AccountShortfall>,
        plan: List<TransferSuggestion>,
    ): List<GroupWarning> = buildList {
        // Bills past their due date that nobody registered: the first thing to do
        progress.forEach { p ->
            val envelope = envelopeList.firstOrNull { it.id == p.envelopeId } ?: return@forEach
            p.payments.orEmpty().filter { it.state == PaymentState.Overdue }.forEach { payment ->
                add(GroupWarning.BillOverdue(envelope.id, envelope.name, payment.name, payment.due, payment.amountCents))
            }
        }
        progress
            .filter { it.state == ProgressState.Overspent }
            .mapNotNull { p -> envelopeList.firstOrNull { it.id == p.envelopeId }?.let { GroupWarning.EnvelopeOverspent(it.id, it.name, abs(p.currentCents)) } }
            .sortedBy { it.name.lowercase() }
            .let { addAll(it) }
        shortfalls.forEach { shortfall ->
            val account = accountList.firstOrNull { it.id == shortfall.accountId } ?: return@forEach
            val date = detail.getProjection(account.id).getOrNull()?.let { shortfallDate(it, shortfall.lowestCents) }
            val hints = plan.filter { it.toAccountId == account.id }.map { suggestion ->
                val from = suggestion.fromAccountId?.let { id -> accountList.firstOrNull { it.id == id } }
                TransferHint(
                    suggestion = suggestion,
                    fromName = from?.name,
                    crossing = when {
                        !suggestion.crossesBoundary || from == null -> null
                        account.inEnvelopes -> BoundaryCrossing.Enters
                        else -> BoundaryCrossing.Leaves
                    },
                )
            }
            add(GroupWarning.AccountShortfallOn(account.id, account.name, shortfall.lowestCents, date ?: outlook.periodEnd, hints))
        }
        if (outlook.committedShortfallCents > 0) add(GroupWarning.CommitmentsShortfall(outlook.committedShortfallCents))
        // Going fast: spending ahead of the days gone by, for envelopes not already overspent (those have their own line)
        progress
            .filter { it.pace == SpendingPace.Ahead && it.state != ProgressState.Overspent }
            .mapNotNull { p -> envelopeList.firstOrNull { it.id == p.envelopeId }?.let { GroupWarning.EnvelopeFast(it.id, it.name) } }
            .sortedBy { it.name.lowercase() }
            .let { addAll(it) }
    }

    private class TopReads(
        val today: Result<LocalDate>,
        val outlook: Result<GroupOutlook>,
        val pending: Result<List<DueOccurrence>>,
        val accounts: Result<List<Account>>,
        val envelopes: Result<List<Envelope>>,
        val progress: Result<List<EnvelopeProgress>>,
        val shortfalls: Result<List<AccountShortfall>>,
        val projection: Result<List<FreePoint>>,
        val plan: Result<List<TransferSuggestion>>,
        val upcoming: Result<List<DueOccurrence>>,
    )
}

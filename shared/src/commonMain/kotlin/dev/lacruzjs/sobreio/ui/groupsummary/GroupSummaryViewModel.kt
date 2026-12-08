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
import dev.lacruzjs.sobreio.domain.model.AheadRange
import dev.lacruzjs.sobreio.domain.model.DueOccurrence
import dev.lacruzjs.sobreio.domain.model.FreePoint
import dev.lacruzjs.sobreio.domain.model.calendarAfter
import dev.lacruzjs.sobreio.domain.model.Envelope
import dev.lacruzjs.sobreio.domain.model.EnvelopeProgress
import dev.lacruzjs.sobreio.domain.model.GroupOutlook
import dev.lacruzjs.sobreio.domain.model.GroupWarning
import dev.lacruzjs.sobreio.domain.model.NEXT_DUE_WINDOW_DAYS
import dev.lacruzjs.sobreio.domain.model.ProgressState
import dev.lacruzjs.sobreio.domain.model.TransferHint
import dev.lacruzjs.sobreio.domain.model.TransferSuggestion
import dev.lacruzjs.sobreio.domain.model.shortfallDate
import dev.lacruzjs.sobreio.ui.undo.PendingUndoCommits
import dev.lacruzjs.sobreio.ui.loading.ScreenLoad
import dev.lacruzjs.sobreio.ui.loading.revalidate
import kotlinx.coroutines.Job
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
            is GroupSummaryEvent.LookAheadSelected -> lookAhead(event.day)
            GroupSummaryEvent.LookAheadCleared -> _state.update { it.copy(lookAheadDay = null, lookAhead = null) }
            is GroupSummaryEvent.AheadRangeSelected -> selectAhead(event.range)
            // Handled by the Route, which navigates
            GroupSummaryEvent.ReviewClicked,
            is GroupSummaryEvent.WarningClicked,
            is GroupSummaryEvent.SpendingClicked,
            GroupSummaryEvent.SeeAllEnvelopesClicked,
            is GroupSummaryEvent.TransferClicked,
            -> Unit
        }
    }

    init {
        // Painted from the cache before the first frame when the group was seen recently; read when it was not
        load()
    }

    private var lookAheadJob: Job? = null

    private fun lookAhead(day: LocalDate) {
        _state.update { it.copy(lookAheadDay = day, lookAhead = null) }
        lookAheadJob?.cancel()
        lookAheadJob = viewModelScope.launch {
            summary.getOutlookUntil(groupId, day)
                .onSuccess { figures -> _state.update { if (it.lookAheadDay == day) it.copy(lookAhead = figures) else it } }
                .onFailure { e -> _state.update { it.copy(actionError = e.asAppError()) } }
        }
    }

    private fun load() {
        loads.start {
            // A delete made final as the previous screen closed is written before reading
            PendingUndoCommits.await()
            revalidate(onRefreshing = { refreshing -> _state.update { it.copy(isRefreshing = refreshing) } }) { read() }
        }
    }

    /**
     * Two steps (plan de rendimiento, phase 3.1). What the top of the tab shows (the hero, the next movements, the
     * warnings) is read at once and painted; the next movements ask as soon as today's date is in, not after the rest.
     * Then what sits below the fold (spending per envelope, the flows of the last periods), so it does not compete for
     * the database with what is on screen. It used to take three rounds one after another before anything was painted.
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
            val projectionD = async { readProjection(_state.value.aheadRange) }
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
                // The chart only decorates the tab: if it cannot be read, the last one drawn stays
                freeProjection = top.projection.getOrNull()?.points ?: it.freeProjection,
                periodStarts = top.projection.getOrNull()?.periodStarts ?: it.periodStarts,
                pending = top.pending.getOrThrow().filter { o -> o.isReviewable },
                upcoming = top.upcoming.getOrDefault(emptyList()),
                warnings = warnings,
                isLoading = false,
                error = null,
                actionError = null,
            )
        }

        val (spendingResult, flowsResult) = coroutineScope {
            val spendingD = async { summary.getEnvelopeSpending(groupId, outlook.periodStart) }
            val flowsD = async { summary.getPeriodFlows(groupId, FLOW_PERIODS) }
            spendingD.await() to flowsD.await()
        }
        val spending = spendingResult.getOrDefault(emptyList())
            .mapNotNull { row -> envelopeList.firstOrNull { it.id == row.envelopeId }?.let { SpendingBar(it, row.spentCents) } }
            .sortedWith(compareByDescending<SpendingBar> { it.spentCents }.thenBy { it.envelope.name.lowercase() })
            .take(GroupSummaryUiState.MAX_SPENDING_BARS)
        _state.update { it.copy(spending = spending, flows = flowsResult.getOrDefault(emptyList())) }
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

    /**
     * The free-money chart for [ahead] (D-59): the periods it spans, then `group_free_projection` up to the end of the last
     * one. Without the calendar it still reads the current period, as the database does by default.
     */
    private suspend fun readProjection(ahead: AheadRange): Result<FreeChart> {
        val periods = calendar.getPeriodCalendar(groupId, 0, calendarAfter(ahead)).getOrDefault(emptyList())
        val until = periods.maxOfOrNull { it.end }
        val starts = periods.map { it.start }.drop(1)
        return summary.getFreeProjection(groupId, until).map { FreeChart(it.sortedBy { p -> p.day }, starts) }
    }

    private var chartJob: Job? = null

    /** A range that cannot be read goes back to the previous one, chart and chips, with no error over the tab. */
    private fun selectAhead(range: AheadRange) {
        val previous = _state.value.aheadRange
        if (range == previous) return
        _state.update { it.copy(aheadRange = range, isChartLoading = true) }
        chartJob?.cancel()
        chartJob = viewModelScope.launch {
            readProjection(range)
                .onSuccess { chart ->
                    _state.update {
                        if (it.aheadRange != range) it
                        else it.copy(freeProjection = chart.points, periodStarts = chart.periodStarts, isChartLoading = false)
                    }
                }
                .onFailure {
                    _state.update { if (it.aheadRange != range) it else it.copy(aheadRange = previous, isChartLoading = false) }
                }
        }
    }

    /** The rows of the free-money chart and the first day of each later period it spans. */
    private class FreeChart(val points: List<FreePoint>, val periodStarts: List<LocalDate>)

    private suspend fun buildWarnings(
        outlook: GroupOutlook,
        accountList: List<Account>,
        envelopeList: List<Envelope>,
        progress: List<EnvelopeProgress>,
        shortfalls: List<AccountShortfall>,
        plan: List<TransferSuggestion>,
    ): List<GroupWarning> = buildList {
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
    }

    private class TopReads(
        val today: Result<LocalDate>,
        val outlook: Result<GroupOutlook>,
        val pending: Result<List<DueOccurrence>>,
        val accounts: Result<List<Account>>,
        val envelopes: Result<List<Envelope>>,
        val progress: Result<List<EnvelopeProgress>>,
        val shortfalls: Result<List<AccountShortfall>>,
        val projection: Result<FreeChart>,
        val plan: Result<List<TransferSuggestion>>,
        val upcoming: Result<List<DueOccurrence>>,
    )

    private companion object {
        const val FLOW_PERIODS = 6
    }
}

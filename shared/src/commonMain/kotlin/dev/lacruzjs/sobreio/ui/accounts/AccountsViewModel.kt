package dev.lacruzjs.sobreio.ui.accounts

import dev.lacruzjs.sobreio.data.repository.CalendarRepository
import kotlinx.datetime.plus
import dev.lacruzjs.sobreio.data.repository.GroupSummaryRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.lacruzjs.sobreio.data.repository.AccountDetailRepository
import dev.lacruzjs.sobreio.data.repository.AccountRepository
import dev.lacruzjs.sobreio.data.repository.MemberRepository
import dev.lacruzjs.sobreio.domain.model.Account
import dev.lacruzjs.sobreio.domain.error.asAppError
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.account_deleted
import dev.lacruzjs.sobreio.generated.resources.account_reopened
import dev.lacruzjs.sobreio.ui.undo.PendingUndoCommits
import dev.lacruzjs.sobreio.ui.undo.plusOnce
import dev.lacruzjs.sobreio.ui.undo.UndoController
import dev.lacruzjs.sobreio.ui.undo.UndoableAction
import dev.lacruzjs.sobreio.ui.loading.ScreenLoad
import dev.lacruzjs.sobreio.ui.loading.revalidate
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import dev.lacruzjs.sobreio.domain.model.AheadRange
import dev.lacruzjs.sobreio.domain.model.PastRange
import dev.lacruzjs.sobreio.domain.model.calendarAfter
import dev.lacruzjs.sobreio.domain.model.calendarBefore
import dev.lacruzjs.sobreio.domain.model.chartWindow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus
import kotlin.time.Clock

/** The accounts tab of one group. Currency and role come from the group the Route has already loaded. */
class AccountsViewModel(
    private val groupId: String,
    private val accounts: AccountRepository,
    private val members: MemberRepository,
    private val detail: AccountDetailRepository,
    private val summary: GroupSummaryRepository,
    private val calendar: CalendarRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(AccountsUiState())
    val state: StateFlow<AccountsUiState> = _state.asStateFlow()

    private val undo = UndoController(
        scope = viewModelScope,
        onMessage = { message -> _state.update { it.copy(undoMessage = message) } },
        onError = { error -> _state.update { it.copy(actionError = error) } },
    )

    fun onEvent(event: AccountsEvent) {
        when (event) {
            is AccountsEvent.GroupLoaded ->
                _state.update { it.copy(currencyCode = event.currencyCode, canEdit = event.canEdit, canRecord = event.canRecord) }
            AccountsEvent.Refresh -> {
                // A delete still waiting for its snackbar must be final before the list is read again
                undo.commit()
                load()
            }
            is AccountsEvent.DeleteClicked -> delete(event.accountId)
            is AccountsEvent.ReopenClicked -> reopen(event.accountId)
            is AccountsEvent.PastRangeSelected -> selectChartRange(event.range, _state.value.aheadRange)
            is AccountsEvent.AheadRangeSelected -> selectChartRange(_state.value.pastRange, event.range)
            AccountsEvent.UndoClicked -> undo.undo()
            AccountsEvent.UndoExpired -> undo.commit()
            // Handled by the Route, which opens the form or the detail
            is AccountsEvent.EditClicked, is AccountsEvent.OpenClicked, is AccountsEvent.TransferClicked -> Unit
        }
    }

    override fun onCleared() {
        // viewModelScope is cancelled by now; a pending action still has to be made final
        undo.commitDetached()
    }

    private val loads = ScreenLoad(viewModelScope)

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

    /** Everything at once (plan de rendimiento, phase 1): the list and its figures, and each secondary block on its own. */
    private suspend fun read() = coroutineScope {
        // Each row's end of period; without it the rows simply leave that line out
        launch { detail.getForecasts(groupId).onSuccess { map -> _state.update { it.copy(forecasts = map) } } }
        launch { loadBalanceSeries() }
        launch { loadOutlook() }
        // Only needed to name holders; without them the rows simply show no holder
        launch { members.getMembers(groupId).onSuccess { list -> _state.update { it.copy(members = list) } } }
        val listD = async { accounts.getAccounts(groupId) }
        val summaryD = async { accounts.getSummary(groupId) }
        val list = listD.await()
        val summary = summaryD.await()
        val failure = list.exceptionOrNull() ?: summary.exceptionOrNull()
        if (failure != null) {
            // With figures on screen a failed refresh keeps them and says so above the list
            _state.update {
                if (it.isLoading) it.copy(isLoading = false, error = failure.asAppError())
                else it.copy(actionError = failure.asAppError())
            }
            return@coroutineScope
        }
        val (archived, live) = list.getOrThrow().partition { it.isArchived }
        val figures = summary.getOrThrow()
        _state.update {
            it.copy(
                accounts = live.sortedByName(),
                archivedAccounts = archived.sortedByName(),
                totalCents = figures.totalCents,
                inEnvelopesCents = figures.inEnvelopesCents,
                outsideCents = figures.outsideCents,
                isLoading = false,
                error = null,
            )
        }
    }

    /**
     * The hero card's chart (D-59): the group's total balance from its first movement (at most [AccountsUiState.pastRange]
     * back) to today, and where it is heading until the end of [AccountsUiState.aheadRange] periods, with the period starts.
     * Secondary: a failed past leaves the chart out; a failed projection or calendar leaves the past alone.
     */
    private suspend fun loadBalanceSeries() {
        val current = _state.value
        val past = current.pastRange
        val ahead = current.aheadRange
        val (today, historyStart, periods) = coroutineScope {
            val todayD = async { calendar.getToday(groupId).getOrNull() }
            val start = async { accounts.getHistoryStart(groupId) }
            val periods = async { calendar.getPeriodCalendar(groupId, calendarBefore(past), calendarAfter(ahead)) }
            val day = todayD.await() ?: return@coroutineScope Triple(null, null, emptyList())
            // Without the answer the chart looks the whole range back, as it used to; null only means "no money yet"
            Triple(day, start.await().getOrElse { day.minus(past.months, DateTimeUnit.MONTH) }, periods.await().getOrDefault(emptyList()))
        }
        if (today == null) return
        val window = chartWindow(today, past, historyStart, periods)
        val (series, projection) = coroutineScope {
            val series = async { accounts.getBalanceSeries(groupId, window.from, today, CHART_POINTS) }
            val projection = async { window.until?.let { accounts.getBalanceProjection(groupId, it) } }
            series.await() to projection.await()
        }
        _state.update {
            // Another range was chosen meanwhile: its own read fills the chart
            if (it.pastRange != past || it.aheadRange != ahead) return@update it
            it.copy(
                today = today,
                balanceSeries = series.getOrNull()?.sortedBy { p -> p.day } ?: it.balanceSeries,
                balanceProjection = projection?.getOrNull()?.sortedBy { p -> p.day } ?: emptyList(),
                periodStarts = window.periodStarts,
                isChartLoading = false,
            )
        }
    }

    private var chartJob: Job? = null

    private fun selectChartRange(past: PastRange, ahead: AheadRange) {
        if (past == _state.value.pastRange && ahead == _state.value.aheadRange) return
        _state.update { it.copy(pastRange = past, aheadRange = ahead, isChartLoading = true) }
        chartJob?.cancel()
        chartJob = viewModelScope.launch {
            loadBalanceSeries()
            _state.update { it.copy(isChartLoading = false) }
        }
    }

    /**
     * The wide layout's left column: what the plan suggests moving and what is due in the accounts until the end of the
     * period. Secondary: a failure leaves that block out.
     */
    private suspend fun loadOutlook() = coroutineScope {
        launch { summary.getTransferPlan(groupId).onSuccess { list -> _state.update { it.copy(plan = list) } } }
        val todayD = async { calendar.getToday(groupId).getOrNull() }
        val periodD = async { calendar.getCurrentPeriod(groupId).getOrNull() }
        val today = todayD.await() ?: return@coroutineScope
        val period = periodD.await() ?: return@coroutineScope
        val from = today.plus(1, DateTimeUnit.DAY)
        if (from > period.end) {
            _state.update { it.copy(upcoming = emptyList(), periodEnd = period.end) }
            return@coroutineScope
        }
        summary.getUpcoming(groupId, from, period.end).onSuccess { list ->
            _state.update { it.copy(upcoming = list.sortedBy { o -> o.dueDate }, periodEnd = period.end) }
        }
    }

    private fun List<Account>.sortedByName() = sortedBy { it.name.lowercase() }

    /**
     * No confirmation: the account disappears at once and is archived right away, so a refusal (balance not zero,
     * live commitments) comes back immediately and the row returns. The snackbar's "Undo" unarchives it.
     */
    private fun delete(accountId: String) {
        val current = _state.value
        if (!current.canEdit) return
        val account = current.accounts.firstOrNull { it.id == accountId } ?: return
        // Only one destructive action at a time: the previous one becomes final
        undo.commit()
        val archived = account.copy(archivedAt = Clock.System.now().toString())
        _state.update {
            it.copy(
                accounts = it.accounts - account,
                archivedAccounts = (it.archivedAccounts + archived).sortedByName(),
                actionError = null,
            )
        }
        val restore = {
            _state.update {
                it.copy(
                    accounts = it.accounts.plusOnce(account) { a -> a.id }.sortedByName(),
                    archivedAccounts = it.archivedAccounts - archived,
                )
            }
            load()
        }
        viewModelScope.launch {
            accounts.archiveAccount(account.id)
                .onSuccess {
                    undo.show(
                        UndoableAction(
                            message = Res.string.account_deleted,
                            argument = account.name,
                            commit = { Result.success(Unit) },
                            undo = { accounts.unarchiveAccount(account.id) },
                            restore = restore,
                        ),
                    )
                }
                .onFailure { e ->
                    restore()
                    _state.update { it.copy(actionError = e.asAppError()) }
                }
        }
    }

    /** Owner or admin of an archived account: it becomes live again and moves to the main list; "Undo" archives it again. */
    private fun reopen(accountId: String) {
        val current = _state.value
        if (!current.canEdit) return
        val account = current.archivedAccounts.firstOrNull { it.id == accountId } ?: return
        // Only one destructive action at a time: the previous one becomes final
        undo.commit()
        _state.update { it.copy(actionError = null) }
        viewModelScope.launch {
            accounts.unarchiveAccount(account.id)
                .onSuccess {
                    _state.update {
                        it.copy(
                            accounts = (it.accounts + account.copy(archivedAt = null)).sortedByName(),
                            archivedAccounts = it.archivedAccounts - account,
                        )
                    }
                    undo.show(
                        UndoableAction(
                            message = Res.string.account_reopened,
                            argument = account.name,
                            commit = { Result.success(Unit) },
                            undo = { accounts.archiveAccount(account.id) },
                            restore = { load() },
                        ),
                    )
                }
                .onFailure { e -> _state.update { it.copy(actionError = e.asAppError()) } }
        }
    }

    private companion object {
        const val CHART_POINTS = 60
    }
}

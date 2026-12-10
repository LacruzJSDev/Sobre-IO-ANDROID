package dev.lacruzjs.sobreio.ui.accountdetail

import dev.lacruzjs.sobreio.ui.undo.PendingDeletions
import dev.lacruzjs.sobreio.ui.movementdetail.movementDeleteAction
import dev.lacruzjs.sobreio.domain.model.Movement
import dev.lacruzjs.sobreio.data.repository.MovementRepository
import dev.lacruzjs.sobreio.data.repository.CalendarRepository
import kotlinx.datetime.LocalDate
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.lacruzjs.sobreio.data.repository.AccountDetailRepository
import dev.lacruzjs.sobreio.data.repository.AccountRepository
import dev.lacruzjs.sobreio.data.repository.BankImportRepository
import dev.lacruzjs.sobreio.data.repository.EnvelopeRepository
import dev.lacruzjs.sobreio.data.repository.GroupRepository
import dev.lacruzjs.sobreio.data.repository.MemberRepository
import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.domain.error.asAppError
import dev.lacruzjs.sobreio.domain.model.AccountMovement
import dev.lacruzjs.sobreio.domain.model.Envelope
import dev.lacruzjs.sobreio.domain.model.EnvelopeKind
import dev.lacruzjs.sobreio.domain.model.Member
import dev.lacruzjs.sobreio.domain.model.hasSeveralMembers
import dev.lacruzjs.sobreio.domain.model.shortfallDate
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.adjustment_recorded
import dev.lacruzjs.sobreio.generated.resources.validation_amount_invalid
import dev.lacruzjs.sobreio.ui.format.parseMoneyInput
import dev.lacruzjs.sobreio.ui.undo.PendingUndoCommits
import dev.lacruzjs.sobreio.ui.undo.UndoController
import dev.lacruzjs.sobreio.ui.undo.UndoableAction
import dev.lacruzjs.sobreio.ui.loading.ScreenLoad
import dev.lacruzjs.sobreio.ui.loading.revalidate
import dev.lacruzjs.sobreio.ui.loading.stopIfCachePass
import kotlinx.coroutines.Job
import dev.lacruzjs.sobreio.domain.model.AheadRange
import dev.lacruzjs.sobreio.domain.model.ChartWindow
import dev.lacruzjs.sobreio.domain.model.PastRange
import dev.lacruzjs.sobreio.domain.model.PeriodRange
import dev.lacruzjs.sobreio.domain.model.calendarAfter
import dev.lacruzjs.sobreio.domain.model.calendarBefore
import dev.lacruzjs.sobreio.domain.model.chartWindow
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * One account's detail: balance, charts, forecast, due items, latest movements and the comparison with the bank. Every
 * figure comes from the database through [AccountDetailRepository]; this class only chooses what to ask and joins names.
 * [debounceMillis] is how long typing in the comparison sheet must pause before the database is asked.
 */
class AccountDetailViewModel(
    private val groupId: String,
    private val accountId: String,
    private val groups: GroupRepository,
    private val accounts: AccountRepository,
    private val members: MemberRepository,
    private val envelopes: EnvelopeRepository,
    private val detail: AccountDetailRepository,
    private val imports: BankImportRepository,
    private val calendar: CalendarRepository,
    private val movements: MovementRepository,
    private val debounceMillis: Long = COMPARE_DEBOUNCE_MILLIS,
) : ViewModel() {

    private val _state = MutableStateFlow(AccountDetailUiState())
    val state: StateFlow<AccountDetailUiState> = _state.asStateFlow()

    private val undo = UndoController(
        scope = viewModelScope,
        onMessage = { message -> _state.update { it.copy(undoMessage = message) } },
        onError = { error -> _state.update { it.copy(actionError = error) } },
    )

    private val loads = ScreenLoad(viewModelScope)
    private val deletions = PendingDeletions<String>()
    private var seriesJob: Job? = null
    private var compareJob: Job? = null
    private var hasLoaded = false

    init {
        // Painted from the cache before the first frame when the account was seen recently
        load(showSpinner = false)
    }

    fun onEvent(event: AccountDetailEvent) {
        when (event) {
            AccountDetailEvent.Refresh -> {
                // An adjustment still waiting for its snackbar is final before the screen is read again
                undo.commit()
                load(showSpinner = !hasLoaded)
            }
            AccountDetailEvent.Retry -> load(showSpinner = true)
            is AccountDetailEvent.RangeSelected -> selectRange(event.range, _state.value.aheadRange)
            is AccountDetailEvent.AheadRangeSelected -> selectRange(_state.value.range, event.range)
            is AccountDetailEvent.BalanceDaySelected -> balanceOn(event.day)
            AccountDetailEvent.CompareClicked -> _state.update {
                // A debt on the account suggests a debt on the bank's side too
                it.copy(compare = CompareState(bankIsNegative = (it.account?.balanceCents ?: 0L) < 0L))
            }
            AccountDetailEvent.CompareDismissed -> {
                compareJob?.cancel()
                _state.update { it.copy(compare = null) }
            }
            is AccountDetailEvent.BankBalanceChanged -> bankBalanceChanged(event.value, _state.value.compare?.bankIsNegative ?: false)
            is AccountDetailEvent.BankSignChanged -> {
                val compare = _state.value.compare ?: return
                bankBalanceChanged(compare.bankInput, event.negative)
            }
            AccountDetailEvent.AdjustClicked -> adjust()
            is AccountDetailEvent.DeleteRequested -> deleteMovement(event.movement)
            AccountDetailEvent.UndoClicked -> undo.undo()
            AccountDetailEvent.UndoExpired -> undo.commit()
            // The Route navigates; an adjustment still waiting is made final first, before the screen below reloads
            AccountDetailEvent.BackClicked -> undo.commitDetached()
            // Handled by the Route
            AccountDetailEvent.EditClicked,
            AccountDetailEvent.SeeAllClicked,
            is AccountDetailEvent.MovementClicked,
            AccountDetailEvent.BankImportClicked,
            is AccountDetailEvent.TabSelected,
            -> Unit
        }
    }

    private var balanceDayJob: Job? = null

    private fun balanceOn(day: LocalDate) {
        _state.update { it.copy(balanceDay = day, balanceOnDayCents = null) }
        balanceDayJob?.cancel()
        balanceDayJob = viewModelScope.launch {
            detail.getBalanceAt(accountId, day)
                .onSuccess { cents -> _state.update { if (it.balanceDay == day) it.copy(balanceOnDayCents = cents) else it } }
                .onFailure { e -> _state.update { it.copy(actionError = e.asAppError()) } }
        }
    }

    override fun onCleared() {
        // viewModelScope is cancelled by now; a pending action still has to be made final
        undo.commitDetached()
    }

    private fun load(showSpinner: Boolean) {
        if (showSpinner) _state.update { it.copy(isLoading = true, error = null) }
        loads.start {
            // A delete made final as the previous screen closed is written before reading
            PendingUndoCommits.await()
            revalidate(onRefreshing = { refreshing -> _state.update { it.copy(isRefreshing = refreshing) } }) {
                val failure = loadAll()
                if (failure != null) {
                    // A refresh that fails keeps what is on screen; only a first load turns into the error state
                    if (!hasLoaded) _state.update { it.copy(isLoading = false, error = failure) }
                    else _state.update { it.copy(actionError = failure) }
                }
            }
        }
    }

    /** Reads everything; returns the failure that stops it, or null. */
    private suspend fun loadAll(): AppError? {
        val readStartedAt = deletions.beginRead()
        val groupResult = groups.getGroup(groupId)
        val accountsResult = accounts.getAccounts(groupId)
        (groupResult.exceptionOrNull() ?: accountsResult.exceptionOrNull())?.let { return it.asAppError() }
        val group = groupResult.getOrThrow()
        val allAccounts = accountsResult.getOrThrow()
        val account = allAccounts.firstOrNull { it.id == accountId }
        if (account == null) {
            // A stale list may simply not have it yet: only the database says it is gone
            stopIfCachePass()
            return AppError.NotFound
        }
        val today = calendar.getToday(groupId).getOrElse { return it.asAppError() }
        val range = _state.value.range
        val ahead = _state.value.aheadRange
        val window = chartWindowFor(today, range, ahead)
        val upcomingTo = today.plus(UPCOMING_MONTHS, DateTimeUnit.MONTH)

        return coroutineScope {
            val period = async { calendar.getCurrentPeriod(groupId) }
            val forecast = async { detail.getForecast(groupId, accountId) }
            val series = async { detail.getBalanceSeries(accountId, window.from, today) }
            val projection = async { detail.getProjection(accountId, window.until) }
            val upcoming = async { detail.getUpcoming(groupId, accountId, today, upcomingTo) }
            val movements = async { detail.getLatestMovements(accountId, LATEST_MOVEMENTS) }
            val memberList = async { members.getMembers(groupId) }
            val envelopeList = async { envelopes.getEnvelopes(groupId) }
            // Only for the Bank section's "Last import": a failure leaves it out
            val lastImport = async { imports.getLastImport(accountId) }

            val periodResult = period.await()
            val forecastResult = forecast.await()
            val seriesResult = series.await()
            val projectionResult = projection.await()
            val upcomingResult = upcoming.await()
            val movementsResult = movements.await()
            val failure = periodResult.exceptionOrNull()
                ?: forecastResult.exceptionOrNull()
                ?: seriesResult.exceptionOrNull()
                ?: projectionResult.exceptionOrNull()
                ?: upcomingResult.exceptionOrNull()
                ?: movementsResult.exceptionOrNull()
            if (failure != null) return@coroutineScope failure.asAppError()

            // Only names to show: without them the rows simply lack an author or an envelope
            val people = memberList.await().getOrDefault(emptyList())
            val envelopeNames = envelopeList.await().getOrDefault(emptyList())
            val accountForecast = forecastResult.getOrThrow()
            val projectionRows = projectionResult.getOrThrow()
            val periodEnd = periodResult.getOrThrow().end
            // The forecast is the period's: its lowest day is looked for in the period's rows only
            val shortfall = accountForecast?.takeIf { it.shortfallCents > 0 }
                ?.let { shortfallDate(projectionRows.filter { p -> p.day <= periodEnd }, it.projectedMinCents) }

            _state.update {
                it.copy(
                    isLoading = false,
                    error = null,
                    actionError = null,
                    groupName = group.name,
                    currencyCode = group.currencyCode,
                    canEdit = group.canEdit,
                    canImport = !group.isArchived && !group.isPendingDeletion && !account.isArchived,
                    lastImport = lastImport.await().getOrNull(),
                    account = account,
                    holderName = people.firstOrNull { m -> m.userId == account.ownerUserId }?.displayName,
                    hasSeveralMembers = people.hasSeveralMembers(),
                    today = today,
                    periodEnd = periodEnd,
                    balanceSeries = if (it.range == range) seriesResult.getOrThrow() else it.balanceSeries,
                    isSeriesLoading = false,
                    projection = if (it.aheadRange == ahead) projectionRows else it.projection,
                    projectionUntil = window.until,
                    periodStarts = window.periodStarts,
                    forecast = accountForecast,
                    shortfallDate = shortfall,
                    upcoming = upcomingResult.getOrThrow().take(UPCOMING_ITEMS),
                    movements = deletions.visible(
                        movementsResult.getOrThrow().map { m -> m.toRow(people, envelopeNames, allAccounts.associate { a -> a.id to a.name }) },
                        readStartedAt,
                    ) { row -> row.movement.id },
                )
            }
            hasLoaded = true
            null
        }
    }

    private fun AccountMovement.toRow(
        people: List<Member>,
        envelopeList: List<Envelope>,
        accountNames: Map<String, String>,
    ): MovementRowState {
        val envelope = envelopeId?.let { id -> envelopeList.firstOrNull { it.id == id } }
        return MovementRowState(
            movement = this,
            authorName = people.firstOrNull { it.userId == createdBy }?.displayName,
            envelopeName = envelope?.takeIf { it.kind != EnvelopeKind.System }?.name,
            envelopeIsUnassigned = envelope?.kind == EnvelopeKind.System,
            counterAccountName = counterAccountId?.let { accountNames[it] },
        )
    }

    /**
     * The chart's window (D-59): its start, never before the account's first movement, the end of the last of the [ahead]
     * periods and the period starts between. Secondary reads: without them the chart looks [range] back and to the end of
     * the period, as it used to.
     */
    private suspend fun chartWindowFor(today: LocalDate, range: PastRange, ahead: AheadRange): ChartWindow = coroutineScope {
        val start = async { accounts.getHistoryStart(groupId, accountId) }
        val periods = async { calendar.getPeriodCalendar(groupId, calendarBefore(range), calendarAfter(ahead)) }
        val history = start.await().getOrElse { return@coroutineScope fallbackWindow(today, range, periods.await().getOrNull()) }
        chartWindow(today, range, history, periods.await().getOrDefault(emptyList()))
    }

    private fun fallbackWindow(today: LocalDate, range: PastRange, periods: List<PeriodRange>?): ChartWindow =
        chartWindow(today, range, today.minus(range.months, DateTimeUnit.MONTH), periods ?: emptyList())

    private fun selectRange(range: PastRange, ahead: AheadRange) {
        val current = _state.value
        val today = current.today ?: return
        if (range == current.range && ahead == current.aheadRange) return
        _state.update { it.copy(range = range, aheadRange = ahead, isSeriesLoading = true, actionError = null) }
        seriesJob?.cancel()
        seriesJob = viewModelScope.launch {
            val window = chartWindowFor(today, range, ahead)
            val (series, projection) = coroutineScope {
                val series = async { detail.getBalanceSeries(accountId, window.from, today) }
                val projection = async { detail.getProjection(accountId, window.until) }
                series.await() to projection.await()
            }
            val failure = series.exceptionOrNull() ?: projection.exceptionOrNull()
            _state.update {
                if (failure != null) {
                    it.copy(isSeriesLoading = false, actionError = failure.asAppError())
                } else {
                    it.copy(
                        balanceSeries = series.getOrThrow(),
                        projection = projection.getOrThrow(),
                        projectionUntil = window.until,
                        periodStarts = window.periodStarts,
                        isSeriesLoading = false,
                    )
                }
            }
        }
    }

    private fun bankBalanceChanged(text: String, negative: Boolean) {
        val compare = _state.value.compare?.copy(bankIsNegative = negative) ?: return
        compareJob?.cancel()
        val cents = parseMoneyInput(text)?.let { if (negative) -abs(it) else abs(it) }
        when {
            // Nothing to compare yet
            text.isBlank() ->
                setCompare(compare.copy(bankInput = text, result = null, isComparing = false, inputError = null, error = null))
            cents == null ->
                setCompare(compare.copy(bankInput = text, result = null, isComparing = false, inputError = Res.string.validation_amount_invalid, error = null))
            else -> {
                setCompare(compare.copy(bankInput = text, result = null, isComparing = true, inputError = null, error = null))
                compareJob = viewModelScope.launch {
                    // Typing pauses before the database is asked: only the last value is compared
                    delay(debounceMillis)
                    detail.compareWithBank(accountId, cents)
                        .onSuccess { result ->
                            updateCompare { it.copy(result = result, isComparing = false) }
                        }
                        .onFailure { e ->
                            updateCompare { it.copy(isComparing = false, error = e.asAppError()) }
                        }
                }
            }
        }
    }

    /** A movement deleted from its own screen: its row leaves the latest list at once and the Undo follows. */
    private fun deleteMovement(movement: Movement) {
        if (!movement.canDelete) return
        undo.commit()
        _state.update { it.copy(movements = it.movements.filterNot { row -> row.movement.id == movement.id }, actionError = null) }
        undo.show(
            deletions.hiding(movement.id, movementDeleteAction(movement, movements) {
                // The list shows only the latest few: reading again puts the right ones back
                load(showSpinner = false)
            }),
        )
    }

    private fun adjust() {
        val compare = _state.value.compare ?: return
        val difference = compare.result?.differenceCents ?: return
        if (difference == 0L || compare.isAdjusting) return
        updateCompare { it.copy(isAdjusting = true, error = null) }
        viewModelScope.launch {
            detail.recordAdjustment(accountId, difference)
                .onSuccess { transactionId ->
                    _state.update { it.copy(compare = null) }
                    undo.show(
                        UndoableAction(
                            message = Res.string.adjustment_recorded,
                            argument = "",
                            amountCents = difference,
                            // Nothing waits to be done: the adjustment is already in the ledger
                            commit = { Result.success(Unit) },
                            // The ledger is never deleted: undoing voids the transaction
                            undo = { detail.voidTransaction(transactionId) },
                            restore = { load(showSpinner = false) },
                        ),
                    )
                    load(showSpinner = false)
                }
                .onFailure { e -> updateCompare { it.copy(isAdjusting = false, error = e.asAppError()) } }
        }
    }

    private fun setCompare(value: CompareState) = _state.update { it.copy(compare = value) }

    private fun updateCompare(change: (CompareState) -> CompareState) =
        _state.update { state -> state.copy(compare = state.compare?.let(change)) }

    companion object {
        const val COMPARE_DEBOUNCE_MILLIS = 400L
        /** The detail shows few; the movements icon opens all of them. */
        const val LATEST_MOVEMENTS = 3
        const val UPCOMING_ITEMS = 3
        private const val UPCOMING_MONTHS = 3
    }
}

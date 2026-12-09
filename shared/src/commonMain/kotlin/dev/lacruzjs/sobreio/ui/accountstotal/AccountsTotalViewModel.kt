package dev.lacruzjs.sobreio.ui.accountstotal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.lacruzjs.sobreio.data.repository.AccountRepository
import dev.lacruzjs.sobreio.data.repository.CalendarRepository
import dev.lacruzjs.sobreio.data.repository.GroupRepository
import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.domain.error.asAppError
import dev.lacruzjs.sobreio.domain.model.AheadRange
import dev.lacruzjs.sobreio.domain.model.BalancePoint
import dev.lacruzjs.sobreio.domain.model.PastRange
import dev.lacruzjs.sobreio.domain.model.calendarAfter
import dev.lacruzjs.sobreio.domain.model.calendarBefore
import dev.lacruzjs.sobreio.domain.model.chartWindow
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
import kotlinx.datetime.minus

/** The page of the Accounts tab's card: the total in accounts over time, from the first movement to the periods ahead. */
data class AccountsTotalUiState(
    val currencyCode: String = "EUR",
    /** `group_balance_series`: the total balance from the first movement (at most [pastRange] back) to today. */
    val balanceSeries: List<BalancePoint> = emptyList(),
    /** `group_balance_projection`: where the total is heading from today to the end of [aheadRange]; empty if unread. */
    val balanceProjection: List<BalancePoint> = emptyList(),
    /** How far back and ahead the chart looks; the chips change them. */
    val pastRange: PastRange = PastRange.ThreeMonths,
    val aheadRange: AheadRange = AheadRange.ThreePeriods,
    /** The group's today and the first day of each period inside the chart, for its dotted lines. */
    val today: LocalDate? = null,
    val periodStarts: List<LocalDate> = emptyList(),
    val totalCents: Long = 0,
    /** A new range is on its way: the old chart stays, faded. */
    val isChartLoading: Boolean = false,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: AppError? = null,
)

sealed interface AccountsTotalEvent {
    /** Read everything again; sent when the page is shown, on a remote change and by the retry button. */
    data object Refresh : AccountsTotalEvent

    /** The chips: how far back and ahead the total balance chart looks (D-59). */
    data class PastRangeSelected(val range: PastRange) : AccountsTotalEvent
    data class AheadRangeSelected(val range: AheadRange) : AccountsTotalEvent
}

/**
 * The page the Accounts tab's hero card opens. The chart (D-59): the group's total balance from its first movement (at
 * most [AccountsTotalUiState.pastRange] back) to today, and where it is heading until the end of
 * [AccountsTotalUiState.aheadRange] periods, with the period starts. A failed past leaves the chart out; a failed
 * projection or calendar leaves the past alone.
 */
class AccountsTotalViewModel(
    private val groupId: String,
    private val groups: GroupRepository,
    private val accounts: AccountRepository,
    private val calendar: CalendarRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(AccountsTotalUiState())
    val state: StateFlow<AccountsTotalUiState> = _state.asStateFlow()

    private val loads = ScreenLoad(viewModelScope)

    init {
        // Painted from the cache before the first frame when the group was seen recently; read when it was not
        load()
    }

    fun onEvent(event: AccountsTotalEvent) {
        when (event) {
            AccountsTotalEvent.Refresh -> load()
            is AccountsTotalEvent.PastRangeSelected -> selectRange(event.range, _state.value.aheadRange)
            is AccountsTotalEvent.AheadRangeSelected -> selectRange(_state.value.pastRange, event.range)
        }
    }

    private fun load() {
        loads.start {
            revalidate(onRefreshing = { refreshing -> _state.update { it.copy(isRefreshing = refreshing) } }) { read() }
        }
    }

    private suspend fun read() = coroutineScope {
        val groupD = async { groups.getGroup(groupId) }
        val summaryD = async { accounts.getSummary(groupId) }
        val chartD = async { readChart() }
        val group = groupD.await()
        val summary = summaryD.await()
        chartD.await()
        val failure = group.exceptionOrNull() ?: summary.exceptionOrNull()
        _state.update {
            if (failure != null) {
                if (it.today == null) it.copy(isLoading = false, error = failure.asAppError()) else it.copy(isLoading = false)
            } else {
                it.copy(
                    currencyCode = group.getOrThrow().currencyCode,
                    totalCents = summary.getOrThrow().totalCents,
                    isLoading = false,
                    error = null,
                )
            }
        }
    }

    private companion object {
        const val CHART_POINTS = 60
    }

    private suspend fun readChart() {
        val current = _state.value
        val past = current.pastRange
        val ahead = current.aheadRange
        val (today, historyStart, periods) = coroutineScope {
            val todayD = async { calendar.getToday(groupId).getOrNull() }
            val start = async { accounts.getHistoryStart(groupId) }
            val periods = async { calendar.getPeriodCalendar(groupId, calendarBefore(past), calendarAfter(ahead)) }
            val day = todayD.await() ?: return@coroutineScope Triple(null, null, emptyList())
            // Without the answer the chart looks the whole range back; null only means "no money yet"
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

    private fun selectRange(past: PastRange, ahead: AheadRange) {
        if (past == _state.value.pastRange && ahead == _state.value.aheadRange) return
        _state.update { it.copy(pastRange = past, aheadRange = ahead, isChartLoading = true) }
        chartJob?.cancel()
        chartJob = viewModelScope.launch {
            readChart()
            _state.update { it.copy(isChartLoading = false) }
        }
    }
}

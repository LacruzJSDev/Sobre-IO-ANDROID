package dev.lacruzjs.sobreio.ui.groupprojection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.lacruzjs.sobreio.data.repository.CalendarRepository
import dev.lacruzjs.sobreio.data.repository.GroupRepository
import dev.lacruzjs.sobreio.data.repository.GroupSummaryRepository
import dev.lacruzjs.sobreio.domain.error.asAppError
import dev.lacruzjs.sobreio.domain.model.AheadRange
import dev.lacruzjs.sobreio.domain.model.FreePoint
import dev.lacruzjs.sobreio.domain.model.calendarAfter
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
import kotlinx.datetime.LocalDate

/**
 * The page the Group tab's hero card opens: the free money day by day (`group_free_projection`) for the chosen number of
 * periods, and "Look ahead" (`group_outlook(p_until)`). It reads only what it shows; the tab reads the same answers for
 * its card, so on a warm cache none of them reaches the database twice.
 */
class GroupProjectionViewModel(
    private val groupId: String,
    private val groups: GroupRepository,
    private val summary: GroupSummaryRepository,
    private val calendar: CalendarRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(GroupProjectionUiState())
    val state: StateFlow<GroupProjectionUiState> = _state.asStateFlow()

    private val loads = ScreenLoad(viewModelScope)

    init {
        // Painted from the cache before the first frame when the group was seen recently; read when it was not
        load()
    }

    fun onEvent(event: GroupProjectionEvent) {
        when (event) {
            GroupProjectionEvent.Refresh -> load()
            is GroupProjectionEvent.AheadRangeSelected -> selectAhead(event.range)
            is GroupProjectionEvent.LookAheadSelected -> lookAhead(event.day)
            GroupProjectionEvent.LookAheadCleared -> _state.update { it.copy(lookAheadDay = null, lookAhead = null) }
        }
    }

    private fun load() {
        loads.start {
            revalidate(onRefreshing = { refreshing -> _state.update { it.copy(isRefreshing = refreshing) } }) { read() }
        }
    }

    private suspend fun read() {
        val (group, today, chart) = coroutineScope {
            val groupD = async { groups.getGroup(groupId) }
            val todayD = async { calendar.getToday(groupId) }
            val chartD = async { readProjection(_state.value.aheadRange) }
            Triple(groupD.await(), todayD.await(), chartD.await())
        }
        val failure = group.exceptionOrNull() ?: today.exceptionOrNull() ?: chart.exceptionOrNull()
        if (failure != null) {
            _state.update {
                if (it.today == null) it.copy(isLoading = false, error = failure.asAppError())
                else it.copy(isLoading = false, actionError = failure.asAppError())
            }
            return
        }
        val read = chart.getOrThrow()
        _state.update {
            it.copy(
                currencyCode = group.getOrThrow().currencyCode,
                today = today.getOrThrow(),
                freeProjection = read.points,
                periodStarts = read.periodStarts,
                isLoading = false,
                error = null,
                actionError = null,
            )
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

    /** A range that cannot be read goes back to the previous one, chart and chips, with no error over the page. */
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

    /** The rows of the free-money chart and the first day of each later period it spans. */
    private class FreeChart(val points: List<FreePoint>, val periodStarts: List<LocalDate>)
}

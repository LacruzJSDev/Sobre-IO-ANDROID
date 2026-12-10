package dev.lacruzjs.sobreio.ui.movementsreport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.lacruzjs.sobreio.data.repository.EnvelopeRepository
import dev.lacruzjs.sobreio.data.repository.GroupRepository
import dev.lacruzjs.sobreio.data.repository.MovementRepository
import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.domain.error.asAppError
import dev.lacruzjs.sobreio.domain.model.Envelope
import dev.lacruzjs.sobreio.domain.model.MovementFilter
import dev.lacruzjs.sobreio.domain.model.MovementReport
import dev.lacruzjs.sobreio.ui.loading.ScreenLoad
import dev.lacruzjs.sobreio.ui.loading.revalidate
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The page of the Movements tab's card: the report of [filter]. */
data class MovementsReportUiState(
    val currencyCode: String = "EUR",
    /** `search_movements_report` of the filter in the route; null until it answers. */
    val report: MovementReport? = null,
    /** The group's envelopes, to name the report's rows. */
    val envelopes: List<Envelope> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: AppError? = null,
) {
    fun envelope(id: String?): Envelope? = envelopes.firstOrNull { it.id == id }
}

sealed interface MovementsReportEvent {
    /** Read the report again; sent when the page is shown, on a remote change and by the retry button. */
    data object Refresh : MovementsReportEvent
}

/**
 * Reads the report (`search_movements_report`: in and out per period and per envelope) of the filter the list had when the
 * page was opened. The filter is part of the route, so another filter is another page. Every figure is the database's.
 */
class MovementsReportViewModel(
    private val groupId: String,
    private val filter: MovementFilter,
    private val movements: MovementRepository,
    private val groups: GroupRepository,
    private val envelopes: EnvelopeRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(MovementsReportUiState())
    val state: StateFlow<MovementsReportUiState> = _state.asStateFlow()

    private val loads = ScreenLoad(viewModelScope)

    init {
        // Painted from the cache before the first frame when this filter was seen recently; read when it was not
        load()
    }

    fun onEvent(event: MovementsReportEvent) {
        when (event) {
            MovementsReportEvent.Refresh -> load()
        }
    }

    private fun load() {
        loads.start {
            revalidate(onRefreshing = { refreshing -> _state.update { it.copy(isRefreshing = refreshing) } }) { read() }
        }
    }

    private suspend fun read() = coroutineScope {
        val groupD = async { groups.getGroup(groupId) }
        val reportD = async { movements.getReport(groupId, filter) }
        // Only names the rows: without it they show "unknown envelope"
        val envelopesD = async { envelopes.getEnvelopes(groupId) }
        val group = groupD.await()
        val report = reportD.await()
        val failure = group.exceptionOrNull() ?: report.exceptionOrNull()
        val names = envelopesD.await().getOrNull()
        _state.update {
            if (failure != null) {
                if (it.report == null) it.copy(isLoading = false, error = failure.asAppError()) else it.copy(isLoading = false)
            } else {
                it.copy(
                    currencyCode = group.getOrThrow().currencyCode,
                    report = report.getOrThrow(),
                    envelopes = names ?: it.envelopes,
                    isLoading = false,
                    error = null,
                )
            }
        }
    }
}

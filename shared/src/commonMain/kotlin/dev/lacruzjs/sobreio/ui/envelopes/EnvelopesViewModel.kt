package dev.lacruzjs.sobreio.ui.envelopes

import dev.lacruzjs.sobreio.data.repository.CalendarRepository
import dev.lacruzjs.sobreio.ui.validation.validatePositiveAmount
import kotlinx.datetime.plus
import kotlinx.datetime.DateTimeUnit
import dev.lacruzjs.sobreio.domain.model.CommitmentKind
import dev.lacruzjs.sobreio.data.repository.GroupSummaryRepository
import dev.lacruzjs.sobreio.data.repository.EnvelopeTransferRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.lacruzjs.sobreio.data.repository.EnvelopeRepository
import dev.lacruzjs.sobreio.data.repository.MemberRepository
import dev.lacruzjs.sobreio.domain.model.Envelope
import dev.lacruzjs.sobreio.domain.error.asAppError
import dev.lacruzjs.sobreio.domain.model.EnvelopeKind
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.envelope_deleted
import dev.lacruzjs.sobreio.generated.resources.envelope_reopened
import dev.lacruzjs.sobreio.generated.resources.validation_source_invalid
import dev.lacruzjs.sobreio.ui.format.parseMoneyInput
import dev.lacruzjs.sobreio.ui.undo.PendingUndoCommits
import dev.lacruzjs.sobreio.ui.undo.plusOnce
import dev.lacruzjs.sobreio.ui.undo.UndoController
import dev.lacruzjs.sobreio.ui.undo.UndoableAction
import dev.lacruzjs.sobreio.ui.loading.ScreenLoad
import dev.lacruzjs.sobreio.ui.loading.revalidate
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock

/** The envelopes tab of one group. Currency and role come from the group the Route has already loaded. */
class EnvelopesViewModel(
    private val groupId: String,
    private val envelopes: EnvelopeRepository,
    private val members: MemberRepository,
    private val transfers: EnvelopeTransferRepository,
    private val summary: GroupSummaryRepository,
    private val calendar: CalendarRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(EnvelopesUiState())
    val state: StateFlow<EnvelopesUiState> = _state.asStateFlow()

    private val undo = UndoController(
        scope = viewModelScope,
        onMessage = { message -> _state.update { it.copy(undoMessage = message) } },
        onError = { error -> _state.update { it.copy(actionError = error) } },
    )

    fun onEvent(event: EnvelopesEvent) {
        when (event) {
            is EnvelopesEvent.GroupLoaded ->
                _state.update { it.copy(currencyCode = event.currencyCode, canEdit = event.canEdit) }
            EnvelopesEvent.Refresh -> {
                // A delete still waiting for its snackbar must be final before the list is read again
                undo.commit()
                load()
            }
            is EnvelopesEvent.AssignClicked -> openAssign(event.envelopeId)
            // Handled by the Route, which opens the form, the detail or the moves
            is EnvelopesEvent.EditClicked, is EnvelopesEvent.OpenClicked, EnvelopesEvent.TransfersClicked -> Unit
            is EnvelopesEvent.DeleteClicked -> delete(event.envelopeId)
            is EnvelopesEvent.ReopenClicked -> reopen(event.envelopeId)
            EnvelopesEvent.UndoClicked -> undo.undo()
            EnvelopesEvent.UndoExpired -> undo.commit()
            EnvelopesEvent.SheetDismissed ->
                _state.update { if (it.isSubmitting) it else it.closeSheet() }
            is EnvelopesEvent.AmountChanged ->
                _state.update { it.copy(amount = event.value, amountError = null, submitError = null) }
            is EnvelopesEvent.SourceSelected ->
                _state.update { it.copy(sourceId = event.envelopeId, sourceError = null, submitError = null) }
            EnvelopesEvent.AssignConfirmed -> assign()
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

    private suspend fun read() {
        // A new target becomes an assignment of the current period; a failure here must not stop the list
        envelopes.materializeThroughToday(groupId)
        // The rest at once (plan de rendimiento, phase 1)
        coroutineScope {
            // Only draws the bars: without it the rows simply have none
            launch { envelopes.getProgress(groupId).onSuccess { list -> _state.update { it.copy(progress = list.associateBy { p -> p.envelopeId }) } } }
            // Only needed to name holders; without them the rows simply show no holder
            launch { members.getMembers(groupId).onSuccess { list -> _state.update { it.copy(members = list) } } }
            // Only tells which targets start in a later period (D-53); without it the rows show their bar as usual
            launch { calendar.getToday(groupId).onSuccess { day -> _state.update { it.copy(today = day) } } }
            launch { loadSideColumn() }
            val listD = async { envelopes.getEnvelopes(groupId) }
            val summaryD = async { envelopes.getSummary(groupId) }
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
            val all = list.getOrThrow()
            val figures = summary.getOrThrow()
            val (archived, live) = all.partition { e -> e.isArchived }
            _state.update {
                it.copy(
                    envelopes = live.filter { e -> e.kind != EnvelopeKind.System }.sortedByName(),
                    archivedEnvelopes = archived.filter { e -> e.kind != EnvelopeKind.System }.sortedByName(),
                    unassigned = live.firstOrNull { e -> e.kind == EnvelopeKind.System },
                    summary = figures,
                    isLoading = false,
                    error = null,
                )
            }
        }
    }

    /** The wide layout's left column; secondary, a failure leaves that block out. */
    private suspend fun loadSideColumn() = coroutineScope {
        launch { transfers.getTransfers(groupId, null, 0, LATEST_MOVES).onSuccess { page -> _state.update { it.copy(latestMoves = page.items) } } }
        val todayD = async { calendar.getToday(groupId).getOrNull() }
        val periodD = async { calendar.getCurrentPeriod(groupId).getOrNull() }
        val today = todayD.await() ?: return@coroutineScope
        val period = periodD.await() ?: return@coroutineScope
        val from = today.plus(1, DateTimeUnit.DAY)
        if (from > period.end) {
            _state.update { it.copy(upcomingPayments = emptyList(), periodEnd = period.end) }
            return@coroutineScope
        }
        summary.getUpcoming(groupId, from, period.end).onSuccess { list ->
            val payments = list.filter { it.kind == CommitmentKind.Expense && it.envelopeId != null }.sortedBy { it.dueDate }
            _state.update { it.copy(upcomingPayments = payments, periodEnd = period.end) }
        }
    }

    private fun List<Envelope>.sortedByName() = sortedBy { it.name.lowercase() }

    private fun openAssign(envelopeId: String) {
        val current = _state.value
        val envelope = current.envelopes.firstOrNull { it.id == envelopeId } ?: return
        _state.update {
            it.closeSheet().copy(
                sheet = EnvelopesSheet.Assign,
                assignTarget = envelope,
                sourceId = current.unassigned?.id,
            )
        }
    }

    private fun assign() {
        val current = _state.value
        if (current.isSubmitting || current.sheet != EnvelopesSheet.Assign) return
        val target = current.assignTarget ?: return
        val amount = parseMoneyInput(current.amount)
        val amountError = validatePositiveAmount(amount)
        val sourceId = current.sourceId
        val sourceError = if (sourceId == null || sourceId == target.id) Res.string.validation_source_invalid else null
        if (amountError != null || sourceError != null || amount == null || sourceId == null) {
            _state.update { it.copy(amountError = amountError, sourceError = sourceError) }
            return
        }
        _state.update { it.copy(isSubmitting = true, submitError = null) }
        viewModelScope.launch {
            envelopes.assign(groupId, sourceId, target.id, amount)
                .onSuccess {
                    _state.update { it.closeSheet() }
                    load()
                }
                .onFailure { e -> _state.update { it.copy(isSubmitting = false, submitError = e.asAppError()) } }
        }
    }

    /**
     * No confirmation: the envelope disappears at once and is archived right away, so a refusal (balance not zero,
     * live commitments) comes back immediately and the row returns. The snackbar's "Undo" unarchives it.
     */
    private fun delete(envelopeId: String) {
        val current = _state.value
        if (!current.canEdit) return
        val envelope = current.envelopes.firstOrNull { it.id == envelopeId } ?: return
        // Only one destructive action at a time: the previous one becomes final
        undo.commit()
        val archived = envelope.copy(archivedAt = Clock.System.now().toString())
        _state.update {
            it.copy(
                envelopes = it.envelopes - envelope,
                archivedEnvelopes = (it.archivedEnvelopes + archived).sortedByName(),
                actionError = null,
            )
        }
        val restore = {
            _state.update {
                it.copy(
                    envelopes = it.envelopes.plusOnce(envelope) { e -> e.id }.sortedByName(),
                    archivedEnvelopes = it.archivedEnvelopes - archived,
                )
            }
            load()
        }
        viewModelScope.launch {
            envelopes.archiveEnvelope(envelope.id)
                .onSuccess {
                    undo.show(
                        UndoableAction(
                            message = Res.string.envelope_deleted,
                            argument = envelope.name,
                            commit = { Result.success(Unit) },
                            undo = { envelopes.unarchiveEnvelope(envelope.id) },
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

    /** Owner or admin of an archived envelope: it becomes live again and moves to the main list; "Undo" archives it again. */
    private fun reopen(envelopeId: String) {
        val current = _state.value
        if (!current.canEdit) return
        val envelope = current.archivedEnvelopes.firstOrNull { it.id == envelopeId } ?: return
        // Only one destructive action at a time: the previous one becomes final
        undo.commit()
        _state.update { it.copy(actionError = null) }
        viewModelScope.launch {
            envelopes.unarchiveEnvelope(envelope.id)
                .onSuccess {
                    _state.update {
                        it.copy(
                            envelopes = (it.envelopes + envelope.copy(archivedAt = null)).sortedByName(),
                            archivedEnvelopes = it.archivedEnvelopes - envelope,
                        )
                    }
                    undo.show(
                        UndoableAction(
                            message = Res.string.envelope_reopened,
                            argument = envelope.name,
                            commit = { Result.success(Unit) },
                            undo = { envelopes.archiveEnvelope(envelope.id) },
                            restore = { load() },
                        ),
                    )
                }
                .onFailure { e -> _state.update { it.copy(actionError = e.asAppError()) } }
        }
    }

    /** Closes any sheet and clears the fields of the Assign sheet. */
    private fun EnvelopesUiState.closeSheet() = copy(
        sheet = EnvelopesSheet.None,
        assignTarget = null,
        amount = "",
        amountError = null,
        sourceId = null,
        sourceError = null,
        isSubmitting = false,
        submitError = null,
    )

    private companion object {
        const val LATEST_MOVES = 5
    }
}

package dev.lacruzjs.sobreio.ui.envelopetransfers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.lacruzjs.sobreio.data.repository.EnvelopeRepository
import dev.lacruzjs.sobreio.data.repository.EnvelopeTransferRepository
import dev.lacruzjs.sobreio.data.repository.GroupRepository
import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.domain.error.asAppError
import dev.lacruzjs.sobreio.domain.model.Envelope
import dev.lacruzjs.sobreio.domain.model.EnvelopeKind
import dev.lacruzjs.sobreio.domain.model.EnvelopeTransfer
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.transfer_deleted
import dev.lacruzjs.sobreio.ui.undo.PendingDeletions
import dev.lacruzjs.sobreio.ui.undo.PendingUndoCommits
import dev.lacruzjs.sobreio.ui.undo.UndoController
import dev.lacruzjs.sobreio.ui.undo.plusOnce
import dev.lacruzjs.sobreio.ui.undo.UndoMessage
import dev.lacruzjs.sobreio.ui.undo.UndoableAction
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
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * A move between envelopes of the group with both envelopes resolved ([from] and [to] null when not known, e.g. the
 * hidden "Outside envelopes"). [date] is the day it was entered in the group's time zone.
 */
data class GroupTransferRow(
    val transfer: EnvelopeTransfer,
    val from: Envelope?,
    val to: Envelope?,
    val date: LocalDate,
) {
    val canDelete: Boolean get() = transfer.origin.canVoid
    val canEdit: Boolean get() = transfer.origin.canEdit
}

data class EnvelopeTransfersUiState(
    /** True until the first load ends; later refreshes keep showing the list. */
    val isLoading: Boolean = true,
    /** Reading again from the database with the content on screen: the thin bar under the header. */
    val isRefreshing: Boolean = false,
    val error: AppError? = null,
    val groupName: String = "",
    /** The envelope the list is limited to (opened from its detail), or null for the whole group. */
    val envelopeName: String? = null,
    /** That envelope is the system "Unassigned", whose name the UI translates. */
    val envelopeIsUnassigned: Boolean = false,
    val currencyCode: String = "EUR",
    /** Any member of a live group may create, edit and void moves. */
    val canWrite: Boolean = false,
    /** The live moves loaded so far, newest first, minus the one hidden while its delete waits for the snackbar. */
    val rows: List<GroupTransferRow> = emptyList(),
    /** How many live moves the group has in all (the hidden one does not count). */
    val total: Int = 0,
    val hasMore: Boolean = false,
    val isLoadingMore: Boolean = false,
    val loadMoreFailed: Boolean = false,
    /** Failure of a delete, an undo or a refresh, shown above the list. */
    val actionError: AppError? = null,
    val undoMessage: UndoMessage? = null,
)

sealed interface EnvelopeTransfersEvent {
    /** Sent each time the screen is shown (also when coming back from the form). */
    data object Refresh : EnvelopeTransfersEvent
    data object Retry : EnvelopeTransfersEvent
    /** The list scrolled near its end, or its "Retry" was tapped. */
    data object LoadMore : EnvelopeTransfersEvent
    /** Swipe Delete: the move disappears at once and an Undo snackbar follows. */
    data class DeleteClicked(val transferId: String) : EnvelopeTransfersEvent
    data object UndoClicked : EnvelopeTransfersEvent
    data object UndoExpired : EnvelopeTransfersEvent

    /** Navigation, handled by the Route: the ViewModel ignores them. */
    data object BackClicked : EnvelopeTransfersEvent
    data object NewClicked : EnvelopeTransfersEvent
    data class EditClicked(val transferId: String) : EnvelopeTransfersEvent
}

/**
 * Every live move between envelopes of a group, or of one envelope ([envelopeId], from its detail), newest first, paged.
 * The only place where moves are managed: Edit opens the form; Delete voids the move after the Undo snackbar. A voided
 * monthly target is not generated again in its period (D-53).
 */
class EnvelopeTransfersViewModel(
    private val groupId: String,
    private val envelopeId: String? = null,
    private val groups: GroupRepository,
    private val envelopes: EnvelopeRepository,
    private val transfers: EnvelopeTransferRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(EnvelopeTransfersUiState())
    val state: StateFlow<EnvelopeTransfersUiState> = _state.asStateFlow()

    private val undo = UndoController(
        scope = viewModelScope,
        onMessage = { message -> _state.update { it.copy(undoMessage = message) } },
        onError = { error -> _state.update { it.copy(actionError = error) } },
    )

    private val loads = ScreenLoad(viewModelScope)
    private var loadMoreJob: Job? = null
    private var hasLoaded = false

    /** Moves whose delete is not final: every list published goes through it (a late read, a page, a cache paint). */
    private val deletions = PendingDeletions<String>()

    /** Moves already read (the hidden ones included) and how many live ones the database has. */
    private var fetched = 0
    private var serverTotal = 0

    private var zone: TimeZone = TimeZone.UTC
    private var envelopeById: Map<String, Envelope> = emptyMap()

    init {
        // Painted from the cache before the first frame when it was seen recently
        load(showSpinner = false)
    }

    fun onEvent(event: EnvelopeTransfersEvent) {
        when (event) {
            EnvelopeTransfersEvent.Refresh -> {
                // A delete still waiting for its snackbar is final before the list is read again
                undo.commit()
                load(showSpinner = !hasLoaded)
            }
            EnvelopeTransfersEvent.Retry -> load(showSpinner = true)
            EnvelopeTransfersEvent.LoadMore -> loadMore()
            is EnvelopeTransfersEvent.DeleteClicked -> delete(event.transferId)
            EnvelopeTransfersEvent.UndoClicked -> undo.undo()
            EnvelopeTransfersEvent.UndoExpired -> undo.commit()
            // The Route navigates; a delete still waiting is made final first, before the screen below reloads
            EnvelopeTransfersEvent.BackClicked -> undo.commitDetached()
            EnvelopeTransfersEvent.NewClicked,
            is EnvelopeTransfersEvent.EditClicked,
            -> Unit
        }
    }

    override fun onCleared() {
        undo.commitDetached()
    }

    private fun load(showSpinner: Boolean) {
        if (showSpinner) _state.update { it.copy(isLoading = true, error = null) }
        loads.start {
            // A new first page replaces the pages after it
            loadMoreJob?.cancel()
            // A delete made final a moment ago (Refresh, the screen shown again) is written before reading
            PendingUndoCommits.await()
            revalidate(onRefreshing = { refreshing -> _state.update { it.copy(isRefreshing = refreshing) } }) {
                val failure = loadAll()
                if (failure != null) {
                    if (!hasLoaded) _state.update { it.copy(isLoading = false, error = failure) }
                    else _state.update { it.copy(actionError = failure) }
                }
            }
        }
    }

    private suspend fun loadAll(): AppError? = coroutineScope {
        val readStartedAt = deletions.beginRead()
        val group = async { groups.getGroup(groupId) }
        val envelopeList = async { envelopes.getEnvelopes(groupId) }
        val page = async { transfers.getTransfers(groupId, envelopeId, 0, PAGE_SIZE) }
        val groupResult = group.await()
        val envelopeResult = envelopeList.await()
        val pageResult = page.await()
        (groupResult.exceptionOrNull() ?: envelopeResult.exceptionOrNull() ?: pageResult.exceptionOrNull())
            ?.let { return@coroutineScope it.asAppError() }
        val g = groupResult.getOrThrow()
        zone = runCatching { TimeZone.of(g.timezone) }.getOrDefault(TimeZone.UTC)
        envelopeById = envelopeResult.getOrThrow().associateBy { it.id }
        val items = pageResult.getOrThrow()
        fetched = items.items.size
        serverTotal = items.total
        val visible = deletions.visible(items.items, readStartedAt) { t -> t.id }
        _state.update {
            it.copy(
                isLoading = false,
                error = null,
                actionError = null,
                groupName = g.name,
                envelopeName = envelopeId?.let { id -> envelopeById[id]?.name },
                envelopeIsUnassigned = envelopeId?.let { id -> envelopeById[id]?.kind == EnvelopeKind.System } ?: false,
                currencyCode = g.currencyCode,
                canWrite = !g.isArchived && !g.isPendingDeletion,
                rows = visible.map { t -> t.toRow() },
                total = (serverTotal - deletions.stillCountedBy(readStartedAt)).coerceAtLeast(0),
                hasMore = fetched < serverTotal,
                isLoadingMore = false,
                loadMoreFailed = false,
            )
        }
        hasLoaded = true
        null
    }

    private fun EnvelopeTransfer.toRow() = GroupTransferRow(
        transfer = this,
        from = envelopeById[fromEnvelopeId],
        to = envelopeById[toEnvelopeId],
        date = createdAt.toLocalDateTime(zone).date,
    )

    private fun loadMore() {
        val current = _state.value
        if (current.isLoading || current.isLoadingMore || !current.hasMore) return
        _state.update { it.copy(isLoadingMore = true, loadMoreFailed = false) }
        loadMoreJob = viewModelScope.launch {
            val readStartedAt = deletions.beginRead()
            transfers.getTransfers(groupId, envelopeId, fetched, PAGE_SIZE)
                .onSuccess { page ->
                    fetched += page.items.size
                    serverTotal = page.total
                    val fresh = deletions.visible(page.items, readStartedAt) { t -> t.id }
                    _state.update {
                        // An empty page ends the list even if the total said otherwise (rows voided meanwhile)
                        val more = page.items.isNotEmpty() && fetched < serverTotal
                        // Pages are cut by offset: a move added or voided between two of them shifts the rows, so a row
                        // already on screen can come again, and a lazy list must not hold one key twice
                        val known = it.rows.mapTo(HashSet()) { r -> r.transfer.id }
                        it.copy(
                            rows = it.rows + fresh.filter { t -> t.id !in known }.map { t -> t.toRow() },
                            total = (serverTotal - deletions.stillCountedBy(readStartedAt)).coerceAtLeast(0),
                            hasMore = more,
                            isLoadingMore = false,
                        )
                    }
                }
                .onFailure { _state.update { it.copy(isLoadingMore = false, loadMoreFailed = true) } }
        }
    }

    /** No confirmation: the row goes at once; `voided_at` is written when the snackbar ends without Undo. */
    private fun delete(transferId: String) {
        val current = _state.value
        if (!current.canWrite) return
        val row = current.rows.firstOrNull { it.transfer.id == transferId && it.canDelete } ?: return
        undo.commit()
        _state.update { it.copy(rows = it.rows - row, total = (it.total - 1).coerceAtLeast(0), actionError = null) }
        undo.show(
            deletions.hiding(
                transferId,
                UndoableAction(
                    message = Res.string.transfer_deleted,
                    argument = "",
                    amountCents = row.transfer.amountCents,
                    commit = {
                        transfers.voidTransfer(transferId).onSuccess {
                            // The database no longer has the row, so the next page starts one row earlier. The total
                            // on screen was already lowered when the row was hidden
                            fetched = (fetched - 1).coerceAtLeast(0)
                        }
                    },
                    undo = { Result.success(Unit) },
                    restore = {
                        _state.update {
                            it.copy(
                                rows = it.rows.plusOnce(row) { r -> r.transfer.id }.sortedWith(
                                    compareByDescending<GroupTransferRow> { r -> r.transfer.createdAt }.thenBy { r -> r.transfer.id },
                                ),
                                total = it.total + 1,
                            )
                        }
                    },
                ),
            ),
        )
    }

    companion object {
        const val PAGE_SIZE = 50
    }
}

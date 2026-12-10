package dev.lacruzjs.sobreio.ui.envelopedetail

import dev.lacruzjs.sobreio.ui.undo.UndoController
import dev.lacruzjs.sobreio.ui.undo.PendingDeletions
import dev.lacruzjs.sobreio.ui.movementdetail.movementDeleteAction
import dev.lacruzjs.sobreio.domain.model.Movement
import dev.lacruzjs.sobreio.data.repository.CalendarRepository
import kotlinx.datetime.LocalDate
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.lacruzjs.sobreio.data.repository.AccountRepository
import dev.lacruzjs.sobreio.data.repository.CommitmentRepository
import dev.lacruzjs.sobreio.data.repository.EnvelopeDetailRepository
import dev.lacruzjs.sobreio.data.repository.EnvelopeRepository
import dev.lacruzjs.sobreio.data.repository.GroupRepository
import dev.lacruzjs.sobreio.data.repository.MemberRepository
import dev.lacruzjs.sobreio.data.repository.MovementRepository
import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.domain.error.asAppError
import dev.lacruzjs.sobreio.domain.model.Envelope
import dev.lacruzjs.sobreio.domain.model.EnvelopeKind
import dev.lacruzjs.sobreio.domain.model.EnvelopeOutlook
import dev.lacruzjs.sobreio.domain.model.EnvelopeTransfer
import dev.lacruzjs.sobreio.domain.model.FundingCommitment
import dev.lacruzjs.sobreio.domain.model.MovementFilter
import dev.lacruzjs.sobreio.domain.model.hasSeveralMembers
import dev.lacruzjs.sobreio.ui.undo.PendingUndoCommits
import dev.lacruzjs.sobreio.ui.loading.ScreenLoad
import dev.lacruzjs.sobreio.ui.loading.revalidate
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * One envelope's detail, read only: balance, the period tile, what is really free, the chart, the commitments that fund
 * it, the latest moves between envelopes and the latest movements (both are managed on their own screens). Every figure comes from the database through [EnvelopeDetailRepository] and
 * the existing repositories; this class only chooses what to ask, joins names and signs the moves for this envelope. The
 * system "Unassigned" envelope opens the same screen, read only.
 */
class EnvelopeDetailViewModel(
    private val groupId: String,
    private val envelopeId: String,
    private val groups: GroupRepository,
    private val envelopes: EnvelopeRepository,
    private val members: MemberRepository,
    private val accounts: AccountRepository,
    private val movements: MovementRepository,
    private val commitments: CommitmentRepository,
    private val detail: EnvelopeDetailRepository,
    private val calendar: CalendarRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(EnvelopeDetailUiState())
    val state: StateFlow<EnvelopeDetailUiState> = _state.asStateFlow()

    private val loads = ScreenLoad(viewModelScope)
    private val deletions = PendingDeletions<String>()
    private val undo = UndoController(
        scope = viewModelScope,
        onMessage = { message -> _state.update { it.copy(undoMessage = message) } },
        onError = { error -> _state.update { it.copy(actionError = error) } },
    )
    private var hasLoaded = false

    private var zone: TimeZone = TimeZone.UTC
    private var envelopeList: List<Envelope> = emptyList()

    init {
        // Painted from the cache before the first frame when the envelope was seen recently
        load(showSpinner = false)
    }

    fun onEvent(event: EnvelopeDetailEvent) {
        when (event) {
            EnvelopeDetailEvent.Refresh -> {
                // A delete still waiting for its snackbar is final before the screen is read again
                undo.commit()
                load(showSpinner = !hasLoaded)
            }
            EnvelopeDetailEvent.Retry -> load(showSpinner = true)
            is EnvelopeDetailEvent.DeleteRequested -> deleteMovement(event.movement)
            EnvelopeDetailEvent.UndoClicked -> undo.undo()
            EnvelopeDetailEvent.UndoExpired -> undo.commit()
            is EnvelopeDetailEvent.BalanceDaySelected -> balanceOn(event.day)
            is EnvelopeDetailEvent.OutlookUntilSelected -> outlookUntil(event.day)
            EnvelopeDetailEvent.OutlookUntilCleared -> _state.update { it.copy(outlookUntil = null, outlookUntilFigures = null) }
            // Handled by the Route
            // The Route navigates; a delete still waiting is made final first, before the screen below reloads
            EnvelopeDetailEvent.BackClicked -> undo.commitDetached()
            is EnvelopeDetailEvent.MovementClicked,
            EnvelopeDetailEvent.EditClicked,
            EnvelopeDetailEvent.SeeAllClicked,
            EnvelopeDetailEvent.TransfersClicked,
            is EnvelopeDetailEvent.CommitmentClicked,
            -> Unit
        }
    }

    override fun onCleared() {
        // viewModelScope is cancelled by now; a pending delete still has to be made final
        undo.commitDetached()
    }

    /** A movement deleted from its own screen: its row leaves the latest list at once and the Undo follows. */
    private fun deleteMovement(movement: Movement) {
        if (!movement.canDelete) return
        undo.commit()
        _state.update { it.copy(latestMovements = it.latestMovements.filterNot { m -> m.id == movement.id }, actionError = null) }
        undo.show(
            deletions.hiding(movement.id, movementDeleteAction(movement, movements) {
                // The list shows only the latest few: reading again puts the right ones back
                load(showSpinner = false)
            }),
        )
    }

    private var balanceDayJob: Job? = null
    private var outlookJob: Job? = null

    private fun balanceOn(day: LocalDate) {
        _state.update { it.copy(balanceDay = day, balanceOnDayCents = null) }
        balanceDayJob?.cancel()
        balanceDayJob = viewModelScope.launch {
            detail.getBalanceAt(envelopeId, day)
                .onSuccess { cents -> _state.update { if (it.balanceDay == day) it.copy(balanceOnDayCents = cents) else it } }
                .onFailure { e -> _state.update { it.copy(actionError = e.asAppError()) } }
        }
    }

    private fun outlookUntil(day: LocalDate) {
        _state.update { it.copy(outlookUntil = day, outlookUntilFigures = null) }
        outlookJob?.cancel()
        outlookJob = viewModelScope.launch {
            detail.getOutlookUntil(groupId, envelopeId, day)
                .onSuccess { figures -> _state.update { if (it.outlookUntil == day) it.copy(outlookUntilFigures = figures) else it } }
                .onFailure { e -> _state.update { it.copy(actionError = e.asAppError()) } }
        }
    }

    // Loading ------------------------------------------------------------------------------------------------------

    private fun load(showSpinner: Boolean) {
        if (showSpinner) _state.update { it.copy(isLoading = true, error = null) }
        loads.start {
            // A delete made final as the moves screen closed is written before reading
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
        val envelopeResult = detail.getEnvelope(envelopeId)
        (groupResult.exceptionOrNull() ?: envelopeResult.exceptionOrNull())?.let { return it.asAppError() }
        val group = groupResult.getOrThrow()
        val envelope = envelopeResult.getOrThrow()
        val isUnassigned = envelope.kind == EnvelopeKind.System
        // The outlook only covers live spending and saving envelopes
        val hasOutlook = !isUnassigned && !envelope.isArchived

        return coroutineScope {
            val periods = async { detail.getPeriods(envelopeId, CHART_PERIODS) }
            val outlook = async { if (hasOutlook) detail.getOutlook(groupId, envelopeId) else Result.success<EnvelopeOutlook?>(null) }
            val transfers = async { detail.getTransfers(envelopeId, 0, LATEST_TRANSFERS) }
            val latest = async { movements.search(groupId, MovementFilter(envelopeId = envelopeId), LATEST_MOVEMENTS, after = null) }
            val context = async { calendar.getDateContext(groupId) }
            val fundingCandidates = async {
                if (isUnassigned) Result.success(emptyList<FundingCommitment>()) else detail.getFundingCommitments(envelopeId)
            }
            val memberList = async { members.getMembers(groupId) }
            val envelopeNames = async { envelopes.getEnvelopes(groupId) }
            val accountList = async { accounts.getAccounts(groupId) }
            val summaryRead = async { if (isUnassigned) envelopes.getSummary(groupId) else null }
            // Failure ignored: the header just has no track
            val progressRead = async { if (hasOutlook) envelopes.getProgress(groupId) else null }

            val periodsResult = periods.await()
            val outlookResult = outlook.await()
            val transfersResult = transfers.await()
            val latestResult = latest.await()
            val contextResult = context.await()
            val candidatesResult = fundingCandidates.await()
            val failure = periodsResult.exceptionOrNull()
                ?: outlookResult.exceptionOrNull()
                ?: transfersResult.exceptionOrNull()
                ?: latestResult.exceptionOrNull()
                ?: contextResult.exceptionOrNull()
                ?: candidatesResult.exceptionOrNull()
            if (failure != null) return@coroutineScope failure.asAppError()

            // Which candidates reserve money in the current cycle is the database's to say
            val statuses = candidatesResult.getOrThrow()
                .map { candidate -> async { candidate to commitments.getFundingStatus(candidate.commitmentId) } }
                .awaitAll()
            statuses.firstNotNullOfOrNull { (_, status) -> status.exceptionOrNull() }?.let { return@coroutineScope it.asAppError() }
            val funding = statuses.mapNotNull { (candidate, status) ->
                status.getOrThrow()?.takeIf { it.envelopeId == envelopeId }?.let {
                    FundingRow(candidate.commitmentId, candidate.accountId, candidate.name, candidate.kind, it.thisPeriodCents, it.nextDueDate)
                }
            }

            // Only names to show: without them the rows simply lack a holder or a second line
            val people = memberList.await().getOrDefault(emptyList())
            envelopeList = envelopeNames.await().getOrDefault(emptyList())
            val accountRows = accountList.await().getOrDefault(emptyList())

            val today = contextResult.getOrThrow().today
            val periodRows = periodsResult.getOrThrow()
            zone = runCatching { TimeZone.of(group.timezone) }.getOrDefault(TimeZone.UTC)
            val page = transfersResult.getOrThrow()

            _state.update {
                it.copy(
                    isLoading = false,
                    error = null,
                    actionError = null,
                    groupName = group.name,
                    currencyCode = group.currencyCode,
                    canEdit = group.canEdit,
                    envelope = envelope,
                    progress = progressRead.await()?.getOrNull()?.firstOrNull { p -> p.envelopeId == envelopeId },
                    holderName = people.firstOrNull { m -> m.userId == envelope.ownerUserId }?.displayName,
                    hasSeveralMembers = people.hasSeveralMembers(),
                    summary = summaryRead.await()?.getOrNull(),
                    period = periodRows.firstOrNull { p -> p.contains(today) } ?: periodRows.lastOrNull(),
                    chartPeriods = periodRows,
                    outlook = outlookResult.getOrThrow(),
                    today = today,
                    funding = funding,
                    transfers = page.items.map { t -> t.toRow() },
                    latestMovements = deletions.visible(latestResult.getOrThrow().items, readStartedAt) { m -> m.id },
                    accountNames = accountRows.associate { a -> a.id to a.name },
                    hasSeveralAccounts = accountRows.count { a -> !a.isArchived } > 1,
                )
            }
            hasLoaded = true
            null
        }
    }

    // Moves between envelopes ----------------------------------------------------------------------------------------

    private fun EnvelopeTransfer.toRow(): TransferRow {
        val incoming = toEnvelopeId == envelopeId
        val other = envelopeList.firstOrNull { it.id == if (incoming) fromEnvelopeId else toEnvelopeId }
        return TransferRow(
            transfer = this,
            signedCents = if (incoming) amountCents else -amountCents,
            otherName = other?.takeIf { it.kind != EnvelopeKind.System }?.name,
            otherIsUnassigned = other?.kind == EnvelopeKind.System,
            date = createdAt.toLocalDateTime(zone).date,
        )
    }

    companion object {
        const val CHART_PERIODS = 6
        /** The detail shows few of each; the icons of their sections open all of them. */
        const val LATEST_TRANSFERS = 3
        const val LATEST_MOVEMENTS = 3
    }
}

package dev.lacruzjs.sobreio.ui.movementdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.lacruzjs.sobreio.data.repository.AccountRepository
import dev.lacruzjs.sobreio.data.repository.EnvelopeRepository
import dev.lacruzjs.sobreio.data.repository.GroupRepository
import dev.lacruzjs.sobreio.data.repository.MemberRepository
import dev.lacruzjs.sobreio.data.repository.MovementDetailRepository
import dev.lacruzjs.sobreio.data.repository.TagRepository
import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.domain.error.asAppError
import dev.lacruzjs.sobreio.domain.model.MovementSource
import dev.lacruzjs.sobreio.ui.loading.ScreenLoad
import dev.lacruzjs.sobreio.ui.loading.revalidate
import dev.lacruzjs.sobreio.ui.loading.stopIfCachePass
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * One movement, read only: its figure, kind and date, the data that go with it (account, envelope, tags, note, who
 * entered it, where it came from) and, in the screen, its change history. It shows and never manages: edit and duplicate
 * open the form, and Delete hands the movement to the list below ([MovementDeleteHandoff]), which hides it with an Undo.
 */
class MovementDetailViewModel(
    private val groupId: String,
    private val movementId: String,
    private val source: MovementSource,
    private val details: MovementDetailRepository,
    private val groups: GroupRepository,
    private val accounts: AccountRepository,
    private val envelopes: EnvelopeRepository,
    private val tags: TagRepository,
    private val members: MemberRepository,
    private val handoff: MovementDeleteHandoff,
) : ViewModel() {

    private val _state = MutableStateFlow(MovementDetailUiState())
    val state: StateFlow<MovementDetailUiState> = _state.asStateFlow()

    private val loads = ScreenLoad(viewModelScope)
    private var hasLoaded = false
    private var deleteRequested = false

    init {
        // Painted from the cache before the first frame when the movement was seen recently
        load(showSpinner = false)
    }

    fun onEvent(event: MovementDetailEvent) {
        when (event) {
            MovementDetailEvent.Refresh -> load(showSpinner = !hasLoaded)
            MovementDetailEvent.Retry -> load(showSpinner = true)
            MovementDetailEvent.DeleteClicked -> {
                val movement = _state.value.movement ?: return
                if (deleteRequested) return
                deleteRequested = true
                handoff.request(movement)
            }
            // Handled by the Route
            MovementDetailEvent.BackClicked, MovementDetailEvent.EditClicked, MovementDetailEvent.DuplicateClicked,
            MovementDetailEvent.AccountClicked, MovementDetailEvent.CounterAccountClicked,
            MovementDetailEvent.EnvelopeClicked, MovementDetailEvent.OriginClicked,
            -> Unit
        }
    }

    private fun load(showSpinner: Boolean) {
        if (showSpinner) _state.update { it.copy(isLoading = true, error = null) }
        loads.start {
            revalidate(onRefreshing = { refreshing -> _state.update { it.copy(isRefreshing = refreshing) } }) { read() }
        }
    }

    private suspend fun read() = coroutineScope {
        // At once (plan de rendimiento, phase 1); the names only decorate the figure
        val detailD = async { details.getDetail(movementId, source) }
        val groupD = async { groups.getGroup(groupId) }
        val accountsD = async { accounts.getAccounts(groupId) }
        val envelopesD = async { envelopes.getEnvelopes(groupId) }
        val tagsD = async { tags.getTags(groupId) }
        val membersD = async { members.getMembers(groupId) }
        val detailResult = detailD.await()
        val groupResult = groupD.await()
        val accountList = accountsD.await().getOrDefault(emptyList())
        val envelopeList = envelopesD.await().getOrDefault(emptyList())
        val tagList = tagsD.await().getOrDefault(emptyList())
        val memberList = membersD.await().getOrDefault(emptyList())

        val failure = detailResult.exceptionOrNull() ?: groupResult.exceptionOrNull()
        if (failure != null) {
            val error = failure.asAppError()
            // A refresh that fails keeps what is on screen; a voided row (not found) or a first failure is the error
            if (!hasLoaded || error == AppError.NotFound) {
                stopIfCachePass()
                _state.update { it.copy(isLoading = false, isRefreshing = false, error = error) }
            }
            return@coroutineScope
        }
        val detail = detailResult.getOrThrow()
        val group = groupResult.getOrThrow()
        val movement = detail.movement
        _state.update {
            it.copy(
                isLoading = false,
                error = null,
                movement = movement,
                currencyCode = group.currencyCode,
                // Like the lists' swipes: every member may, the database guards decide; a frozen group is read only
                canEditGroup = !group.isArchived && !group.isPendingDeletion,
                account = accountList.firstOrNull { a -> a.id == movement.accountId },
                counterAccount = movement.counterAccountId?.let { id -> accountList.firstOrNull { a -> a.id == id } },
                envelope = movement.envelopeId?.let { id -> envelopeList.firstOrNull { e -> e.id == id } },
                tags = movement.tagIds.mapNotNull { id -> tagList.firstOrNull { t -> t.id == id } },
                authorName = movement.createdBy?.let { id -> memberList.firstOrNull { m -> m.userId == id }?.displayName },
                origin = detail.origin,
            )
        }
        hasLoaded = true
    }
}

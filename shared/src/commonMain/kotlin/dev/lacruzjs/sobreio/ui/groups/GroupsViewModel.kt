package dev.lacruzjs.sobreio.ui.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.lacruzjs.sobreio.data.local.LastGroupStore
import dev.lacruzjs.sobreio.data.repository.AuthRepository
import dev.lacruzjs.sobreio.data.repository.GroupRepository
import dev.lacruzjs.sobreio.domain.error.asAppError
import dev.lacruzjs.sobreio.domain.model.AuthState
import dev.lacruzjs.sobreio.domain.model.Group
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.group_archived_message
import dev.lacruzjs.sobreio.generated.resources.group_deleted
import dev.lacruzjs.sobreio.generated.resources.group_deletion_cancelled
import dev.lacruzjs.sobreio.generated.resources.group_reopened
import dev.lacruzjs.sobreio.generated.resources.group_left
import dev.lacruzjs.sobreio.ui.validation.validateRequired
import dev.lacruzjs.sobreio.ui.undo.PendingDeletions
import dev.lacruzjs.sobreio.ui.undo.PendingUndoCommits
import dev.lacruzjs.sobreio.ui.undo.plusOnce
import dev.lacruzjs.sobreio.ui.undo.UndoController
import dev.lacruzjs.sobreio.ui.undo.UndoableAction
import dev.lacruzjs.sobreio.ui.loading.revalidate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class GroupsViewModel(
    private val groups: GroupRepository,
    private val auth: AuthRepository,
    private val lastGroup: LastGroupStore,
) : ViewModel() {

    private val _state = MutableStateFlow(GroupsUiState())
    val state: StateFlow<GroupsUiState> = _state.asStateFlow()

    private val undo = UndoController(
        scope = viewModelScope,
        onMessage = { message -> _state.update { it.copy(undoMessage = message) } },
        onError = { error -> _state.update { it.copy(actionError = error) } },
    )

    /** Groups the user is leaving whose write is not final: a late read must not bring them back. */
    private val leaving = PendingDeletions<String>()

    init {
        // Painted from the cache before the first frame when the list was seen recently
        load()
    }

    fun onEvent(event: GroupsEvent) {
        when (event) {
            GroupsEvent.Refresh -> {
                // A leave still waiting for its snackbar must be final before the list is read again
                undo.commit()
                load()
            }
            is GroupsEvent.ArchiveClicked -> archive(event.groupId)
            is GroupsEvent.DeleteClicked -> delete(event.groupId)
            is GroupsEvent.LeaveClicked -> leave(event.groupId)
            GroupsEvent.UndoClicked -> undo.undo()
            GroupsEvent.UndoExpired -> undo.commit()
            GroupsEvent.SignOutClicked -> signOut()
            GroupsEvent.JoinClicked -> _state.update { it.openSheet(GroupsSheet.Join) }
            GroupsEvent.SheetDismissed -> _state.update { if (it.isSubmitting) it else it.copy(sheet = GroupsSheet.None) }
            is GroupsEvent.ReopenClicked -> reopen(event.groupId)
            is GroupsEvent.CancelDeletionClicked -> cancelDeletion(event.groupId)
            is GroupsEvent.CodeChanged -> _state.update { it.copy(code = event.value, codeError = null, submitError = null) }
            GroupsEvent.JoinConfirmed -> joinGroup()
            GroupsEvent.NavigationHandled -> _state.update { it.copy(navigateToGroup = null) }
            // Handled by the Route, which owns the back stack
            GroupsEvent.ProfileClicked, GroupsEvent.NewGroupClicked, is GroupsEvent.GroupClicked -> Unit
        }
    }

    override fun onCleared() {
        // viewModelScope is cancelled by now; a leave the user did not undo still has to reach the database
        undo.commitDetached()
    }

    private fun load() {
        viewModelScope.launch {
            revalidate(onRefreshing = { refreshing -> _state.update { it.copy(isRefreshing = refreshing) } }) {
                // A delete made final as the previous screen closed is written before reading
                PendingUndoCommits.await()
                val readStartedAt = leaving.beginRead()
                groups.getGroups()
                    .onSuccess { list -> _state.update { it.withGroups(leaving.visible(list, readStartedAt) { g -> g.id }) } }
                    .onFailure { e ->
                        // A failed refresh keeps the list on screen and says so
                        _state.update { if (it.isLoading) it.copy(isLoading = false, error = e.asAppError()) else it.copy(actionError = e.asAppError()) }
                    }
            }
        }
    }

    private fun signOut() {
        if (_state.value.isSigningOut) return
        _state.update { it.copy(isSigningOut = true, signOutError = null) }
        viewModelScope.launch {
            // On success the session ends and root navigation shows sign-in
            auth.signOut()
                .onSuccess { _state.update { it.copy(isSigningOut = false) } }
                .onFailure { e -> _state.update { it.copy(isSigningOut = false, signOutError = e.asAppError()) } }
        }
    }

    /** Owner of an archived group: it becomes live again and moves to the main list. */
    private fun reopen(groupId: String) {
        val group = _state.value.archivedGroups.firstOrNull { it.id == groupId && it.isArchived && it.isOwner } ?: return
        _state.update { it.copy(actionError = null) }
        viewModelScope.launch {
            groups.reopenGroup(group.id)
                .onSuccess {
                    load()
                    undo.show(
                        UndoableAction(
                            message = Res.string.group_reopened,
                            argument = group.name,
                            commit = { Result.success(Unit) },
                            undo = { groups.archiveGroup(group.id) },
                            restore = { load() },
                        ),
                    )
                }
                .onFailure { e -> _state.update { it.copy(actionError = e.asAppError()) } }
        }
    }

    /** Owner of a group pending deletion: the request is cancelled and the group is live (or archived) again. */
    private fun cancelDeletion(groupId: String) {
        val group = _state.value.archivedGroups.firstOrNull { it.id == groupId && it.isPendingDeletion && it.isOwner } ?: return
        _state.update { it.copy(actionError = null) }
        viewModelScope.launch {
            groups.cancelGroupDeletion(group.id)
                .onSuccess {
                    load()
                    undo.show(
                        UndoableAction(
                            message = Res.string.group_deletion_cancelled,
                            argument = group.name,
                            commit = { Result.success(Unit) },
                            undo = { groups.requestGroupDeletion(group.id) },
                            restore = { load() },
                        ),
                    )
                }
                .onFailure { e -> _state.update { it.copy(actionError = e.asAppError()) } }
        }
    }

    /** No confirmation: the group moves to the "Archived" section at once and "Undo" reopens it. Owner only. */
    private fun archive(groupId: String) {
        val group = _state.value.groups.firstOrNull { it.id == groupId && it.isOwner } ?: return
        // Only one destructive action at a time: the previous one becomes final
        undo.commit()
        _state.update { it.copy(actionError = null) }
        viewModelScope.launch {
            groups.archiveGroup(group.id)
                .onSuccess {
                    load()
                    undo.show(
                        UndoableAction(
                            message = Res.string.group_archived_message,
                            argument = group.name,
                            commit = { Result.success(Unit) },
                            undo = { groups.reopenGroup(group.id) },
                            restore = { load() },
                        ),
                    )
                }
                .onFailure { e -> _state.update { it.copy(actionError = e.asAppError()) } }
        }
    }

    /**
     * No confirmation: the group disappears at once and a snackbar offers "Undo". The deletion is requested right away
     * (the database keeps the group for 7 days and "Undo" cancels it). Owner only.
     */
    private fun delete(groupId: String) {
        val group = _state.value.groups.firstOrNull { it.id == groupId && it.isOwner } ?: return
        undo.commit()
        _state.update { it.copy(groups = it.groups - group, actionError = null) }
        val restore = { _state.update { it.copy(groups = it.groups.plusOnce(group) { g -> g.id }.sortedByName()) } }
        viewModelScope.launch {
            groups.requestGroupDeletion(group.id)
                .onSuccess {
                    undo.show(
                        UndoableAction(
                            message = Res.string.group_deleted,
                            argument = group.name,
                            commit = { forgetAsLastGroup(group.id); Result.success(Unit) },
                            undo = { groups.cancelGroupDeletion(group.id) },
                            restore = { restore() },
                        ),
                    )
                }
                .onFailure { e ->
                    restore()
                    _state.update { it.copy(actionError = e.asAppError()) }
                }
        }
    }

    /**
     * Leaving cannot be undone in the database, so it waits: it is sent when the snackbar ends without "Undo". The last
     * owner is refused (FZ009) and the row comes back with the error.
     */
    private fun leave(groupId: String) {
        val group = _state.value.groups.firstOrNull { it.id == groupId && !it.isSoleOwner } ?: return
        undo.commit()
        _state.update { it.copy(groups = it.groups - group, actionError = null) }
        undo.show(
            leaving.hiding(
                group.id,
                UndoableAction(
                    message = Res.string.group_left,
                    argument = group.name,
                    commit = { groups.leaveGroup(group.id).onSuccess { forgetAsLastGroup(group.id) } },
                    undo = { Result.success(Unit) },
                    restore = { _state.update { it.copy(groups = it.groups.plusOnce(group) { g -> g.id }.sortedByName()) } },
                ),
            ),
        )
    }

    private suspend fun forgetAsLastGroup(groupId: String) {
        val userId = auth.authState.filterIsInstance<AuthState.SignedIn>().first().user.id
        if (lastGroup.get(userId) == groupId) lastGroup.clear(userId)
    }

    private fun joinGroup() {
        val current = _state.value
        if (current.isSubmitting) return
        val code = current.code.trim()
        val codeError = validateRequired(code)
        if (codeError != null) {
            _state.update { it.copy(codeError = codeError) }
            return
        }
        _state.update { it.copy(isSubmitting = true, submitError = null) }
        viewModelScope.launch {
            groups.joinGroup(code)
                .onSuccess { id -> _state.update { it.opened(id) } }
                .onFailure { e -> _state.update { it.copy(isSubmitting = false, submitError = e.asAppError()) } }
        }
    }

    private fun GroupsUiState.openSheet(sheet: GroupsSheet) = copy(
        sheet = sheet,
        code = "",
        codeError = null,
        submitError = null,
    )

    private fun GroupsUiState.opened(groupId: String) =
        copy(isSubmitting = false, sheet = GroupsSheet.None, navigateToGroup = groupId)

    /** Live groups in the main list; archived ones and the ones pending deletion in the "Archived" section. */
    private fun GroupsUiState.withGroups(all: List<Group>): GroupsUiState {
        val (live, hidden) = all.partition { !it.isArchived && !it.isPendingDeletion }
        val archived = hidden.filter { !it.isPendingDeletion }.sortedByName()
        val pending = hidden.filter { it.isPendingDeletion }.sortedByName()
        return copy(groups = live.sortedByName(), archivedGroups = archived + pending, isLoading = false, error = null)
    }

    private fun List<Group>.sortedByName() = sortedBy { it.name.lowercase() }
}

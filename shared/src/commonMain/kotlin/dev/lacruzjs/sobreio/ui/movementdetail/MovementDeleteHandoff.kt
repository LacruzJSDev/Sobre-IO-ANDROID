package dev.lacruzjs.sobreio.ui.movementdetail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.lacruzjs.sobreio.domain.model.Movement
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import org.koin.compose.koinInject

/**
 * Deleting a movement from its detail: the detail closes and the screen below it (a Movements list, the account or the
 * envelope detail) hides the row and shows the Undo snackbar, through its own `UndoController` and `PendingDeletions`.
 * The detail leaves the request here; the first screen that is on top ([claimMovementDeletes]) takes it, exactly once.
 */
class MovementDeleteHandoff {
    private val _pending = MutableStateFlow<Movement?>(null)
    val pending: StateFlow<Movement?> = _pending.asStateFlow()

    fun request(movement: Movement) {
        _pending.value = movement
    }

    /** The request, or null when someone else took it. */
    fun claim(): Movement? {
        while (true) {
            val current = _pending.value ?: return null
            if (_pending.compareAndSet(current, null)) return current
        }
    }
}

/**
 * What one screen does with the handoff: [refresh] first (its `commit()` of an older delete must come before), then takes
 * every request as it arrives, including one already waiting, until cancelled. [whileActive] wraps the listening (the
 * screen passes "only while resumed").
 */
suspend fun MovementDeleteHandoff.refreshThenClaim(
    refresh: () -> Unit,
    onDelete: (Movement) -> Unit,
    whileActive: suspend (suspend () -> Unit) -> Unit = { it() },
) {
    refresh()
    whileActive { pending.filterNotNull().collect { claim()?.let(onDelete) } }
}

/**
 * The screen's first [refresh] and then, while it is resumed, the delete a movement detail asks for ([onDelete]).
 * Both run in ONE effect so the order is explicit: nothing can be claimed before the first refresh, whenever
 * Navigation 3 resumes the screen. A screen that stays composed under the detail keeps listening.
 */
@Composable
fun ClaimMovementDeletes(refresh: () -> Unit, onDelete: (Movement) -> Unit) {
    val handoff: MovementDeleteHandoff = koinInject()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentRefresh by rememberUpdatedState(refresh)
    val current by rememberUpdatedState(onDelete)
    LaunchedEffect(handoff, lifecycle) {
        handoff.refreshThenClaim({ currentRefresh() }, { current(it) }) { listen ->
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { listen() }
        }
    }
}

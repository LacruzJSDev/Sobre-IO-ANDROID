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

/** While this screen is resumed it takes the delete a movement detail asks for and runs [onDelete] with the movement. */
@Composable
fun ClaimMovementDeletes(onDelete: (Movement) -> Unit) {
    val handoff: MovementDeleteHandoff = koinInject()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val current by rememberUpdatedState(onDelete)
    LaunchedEffect(handoff, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            handoff.pending.filterNotNull().collect { handoff.claim()?.let(current) }
        }
    }
}

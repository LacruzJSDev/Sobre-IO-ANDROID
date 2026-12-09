package dev.lacruzjs.sobreio.ui.undo

import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll

/**
 * The deletes that became final ([UndoController.commit], [UndoController.commitDetached]) and are still being written.
 * A reload that starts as a delete becomes final (a Refresh, a new filter, the screen below once this one closes) could
 * otherwise read the data before the write: the row would come back and the figures would be from before the delete.
 * Screens that read after a delete call [await] before reading.
 */
object PendingUndoCommits {
    private val jobs = MutableStateFlow<Set<Job>>(emptySet())

    fun track(job: Job) {
        jobs.update { it + job }
        job.invokeOnCompletion { jobs.update { set -> set - job } }
    }

    /** Waits for every commit in flight; returns at once when there is none. */
    suspend fun await() {
        jobs.value.joinAll()
    }
}

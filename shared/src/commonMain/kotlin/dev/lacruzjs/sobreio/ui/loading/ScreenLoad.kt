package dev.lacruzjs.sobreio.ui.loading

import dev.lacruzjs.sobreio.data.cache.DataVersion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The load of one screen's data (plan de rendimiento, phase 1). A screen asks for it more than once without new data: its
 * ViewModel from `init` and its Route when shown, the group shell when a tab is selected again. Cancelling the running
 * load each time threw away requests already on their way and asked the database again (10 of them on opening a group).
 *
 * [start] keeps a load that is still running when no data changed since it began ([DataVersion]): its answer is as
 * current as a new one. After a write, a realtime notice or a change of user it cancels it and starts again, as before.
 */
class ScreenLoad(private val scope: CoroutineScope) {
    private var job: Job? = null
    private var startedAt = -1L

    fun start(block: suspend CoroutineScope.() -> Unit) {
        val version = DataVersion.current
        if (job?.isActive == true && version == startedAt) return
        job?.cancel()
        startedAt = version
        job = scope.launch(block = block)
    }
}

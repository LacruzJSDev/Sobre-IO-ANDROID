package dev.lacruzjs.sobreio.ui.loading

import dev.lacruzjs.sobreio.data.cache.DataVersion
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ScreenLoadTest {

    @Test
    fun askingAgainWhileTheSameDataLoadsKeepsTheRunningLoad() = runTest {
        val loads = ScreenLoad(backgroundScope)
        val answer = CompletableDeferred<Unit>()
        var started = 0
        var finished = 0
        val load: suspend kotlinx.coroutines.CoroutineScope.() -> Unit = { started++; answer.await(); finished++ }

        loads.start(load)
        runCurrent()
        // The Route asks again as the screen shows: nothing changed, so the requests on their way are not thrown away
        loads.start(load)
        runCurrent()
        answer.complete(Unit)
        runCurrent()

        assertEquals(1, started)
        assertEquals(1, finished)
    }

    @Test
    fun aChangeOfDataRestartsTheRunningLoad() = runTest {
        val loads = ScreenLoad(backgroundScope)
        val first = CompletableDeferred<Unit>()
        var finished = 0

        loads.start { first.await(); finished++ }
        runCurrent()
        // A write or a realtime notice while it reads: its answer may be old, so it starts again
        DataVersion.bump()
        loads.start { finished += 10 }
        runCurrent()
        first.complete(Unit)
        runCurrent()

        assertEquals(10, finished)
    }

    @Test
    fun aFinishedLoadRunsAgain() = runTest {
        val loads = ScreenLoad(backgroundScope)
        var runs = 0

        loads.start { runs++ }
        runCurrent()
        loads.start { runs++ }
        runCurrent()

        assertEquals(2, runs)
    }
}

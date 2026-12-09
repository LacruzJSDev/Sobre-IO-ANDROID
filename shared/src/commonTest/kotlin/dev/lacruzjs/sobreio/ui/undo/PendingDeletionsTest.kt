package dev.lacruzjs.sobreio.ui.undo

import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.movement_deleted
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class PendingDeletionsTest {

    private val deletions = PendingDeletions<String>()
    private fun action(commit: Result<Unit> = Result.success(Unit), restored: () -> Unit = {}) =
        UndoableAction(Res.string.movement_deleted, "", { commit }, { Result.success(Unit) }, restored)

    private suspend fun shown(readStartedAt: Long) = deletions.visible(listOf("a", "b"), readStartedAt) { it }

    @Test
    fun aHiddenKeyIsFilteredFromReadsThatStartedBeforeAndAfterItsCommit() = runTest {
        val early = deletions.beginRead()
        val wrapped = deletions.hiding("a", action())
        assertEquals(listOf("b"), shown(early))

        wrapped.commit()
        // A read that started before the write finished may still hold the row
        assertEquals(listOf("b"), shown(early))
        assertEquals(1, deletions.size)
    }

    @Test
    fun theFirstReadStartedAfterTheCommitReleasesTheKey() = runTest {
        val wrapped = deletions.hiding("a", action())
        wrapped.commit()

        assertEquals(listOf("a", "b"), shown(deletions.beginRead()))
        assertEquals(0, deletions.size)
    }

    @Test
    fun undoAndAFailedCommitReleaseTheKeyThroughRestore() = runTest {
        var restored = 0
        val undone = deletions.hiding("a", action(restored = { restored++ }))
        undone.restore()
        assertEquals(listOf("a", "b"), shown(deletions.beginRead()))

        val failing = deletions.hiding("b", action(commit = Result.failure(IllegalStateException("x")), restored = { restored++ }))
        failing.commit()
        failing.restore()
        assertEquals(2, restored)
        assertEquals(0, deletions.size)
    }

    @Test
    fun aTotalOnlyLosesTheRowsTheReadStillCounted() {
        val early = deletions.beginRead()
        deletions.hiding("a", action())
        assertEquals(1, deletions.stillCountedBy(early))
        deletions.committed("a")
        assertEquals(1, deletions.stillCountedBy(early))
        assertEquals(0, deletions.stillCountedBy(deletions.beginRead()))
    }
}

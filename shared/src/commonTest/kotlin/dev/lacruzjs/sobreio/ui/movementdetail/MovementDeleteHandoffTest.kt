package dev.lacruzjs.sobreio.ui.movementdetail

import dev.lacruzjs.sobreio.domain.model.Movement
import dev.lacruzjs.sobreio.domain.model.MovementKind
import dev.lacruzjs.sobreio.domain.model.MovementSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MovementDeleteHandoffTest {

    private fun movement(id: String) = Movement(
        id, MovementSource.Transaction, "acc", null, null, MovementKind.Expense, -100, LocalDate(2026, 11, 14), null, null, "t",
    )

    @Test
    fun theFirstScreenToClaimGetsTheRequestAndNobodyElseDoes() {
        val handoff = MovementDeleteHandoff()
        assertNull(handoff.claim())

        handoff.request(movement("m1"))

        assertEquals("m1", handoff.claim()?.id)
        assertNull(handoff.claim())
        assertNull(handoff.pending.value)
    }

    @Test
    fun aNewRequestReplacesOneNobodyClaimed() {
        val handoff = MovementDeleteHandoff()

        handoff.request(movement("m1"))
        handoff.request(movement("m2"))

        assertEquals("m2", handoff.claim()?.id)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aRequestWaitingWhenTheScreenComposesIsClaimedAfterItsFirstRefresh() = runTest(UnconfinedTestDispatcher()) {
        val handoff = MovementDeleteHandoff()
        handoff.request(movement("m1"))
        val order = mutableListOf<String>()

        val job = launch { handoff.refreshThenClaim({ order += "refresh" }, { order += "delete ${it.id}" }) }

        assertEquals(listOf("refresh", "delete m1"), order)
        assertNull(handoff.pending.value)
        job.cancel()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aScreenThatStaysComposedKeepsClaimingLaterRequests() = runTest(UnconfinedTestDispatcher()) {
        val handoff = MovementDeleteHandoff()
        val order = mutableListOf<String>()
        val job = launch { handoff.refreshThenClaim({ order += "refresh" }, { order += "delete ${it.id}" }) }

        handoff.request(movement("m2"))

        assertEquals(listOf("refresh", "delete m2"), order)
        job.cancel()
    }
}

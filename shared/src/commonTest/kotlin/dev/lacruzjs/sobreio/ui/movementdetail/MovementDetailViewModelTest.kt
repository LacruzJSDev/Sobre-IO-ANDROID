package dev.lacruzjs.sobreio.ui.movementdetail

import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.domain.model.Account
import dev.lacruzjs.sobreio.domain.model.AccountKind
import dev.lacruzjs.sobreio.domain.model.Envelope
import dev.lacruzjs.sobreio.domain.model.EnvelopeKind
import dev.lacruzjs.sobreio.domain.model.Group
import dev.lacruzjs.sobreio.domain.model.GroupRole
import dev.lacruzjs.sobreio.domain.model.Member
import dev.lacruzjs.sobreio.domain.model.Movement
import dev.lacruzjs.sobreio.domain.model.MovementKind
import dev.lacruzjs.sobreio.domain.model.MovementOrigin
import dev.lacruzjs.sobreio.domain.model.MovementSource
import dev.lacruzjs.sobreio.domain.model.MovementWithOrigin
import dev.lacruzjs.sobreio.domain.model.Tag
import dev.lacruzjs.sobreio.fake.FakeAccountRepository
import dev.lacruzjs.sobreio.fake.FakeEnvelopeRepository
import dev.lacruzjs.sobreio.fake.FakeGroupRepository
import dev.lacruzjs.sobreio.fake.FakeMemberRepository
import dev.lacruzjs.sobreio.fake.FakeMovementDetailRepository
import dev.lacruzjs.sobreio.fake.FakeTagRepository
import dev.lacruzjs.sobreio.testing.MainDispatcherTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MovementDetailViewModelTest : MainDispatcherTest() {

    private fun movement(
        id: String = "m1",
        source: MovementSource = MovementSource.Transaction,
        kind: MovementKind = MovementKind.Expense,
        counter: String? = null,
        envelope: String? = "food",
        amount: Long = -4_230,
        tags: List<String> = listOf("t1"),
    ) = Movement(
        id = id, source = source, accountId = "acc", counterAccountId = counter, envelopeId = envelope, kind = kind,
        amountCents = amount, date = LocalDate(2026, 11, 14), notes = "Lunch", createdBy = "u1",
        createdAt = "2026-11-14T10:00:00Z", tagIds = tags,
    )

    private val detail = FakeMovementDetailRepository(
        listOf(
            MovementWithOrigin(movement(), MovementOrigin.Commitment("c1", "Rent")),
            MovementWithOrigin(
                movement("m2", MovementSource.AccountTransfer, MovementKind.TransferOut, counter = "cash", envelope = null, tags = emptyList()),
                null,
            ),
        ),
    )
    private val groups = FakeGroupRepository(listOf(Group("g1", "Casa", "EUR", GroupRole.Owner)))
    private val accounts = FakeAccountRepository(
        listOf(Account("acc", "g1", "Bank", AccountKind.Bank, true, 0), Account("cash", "g1", "Cash", AccountKind.Cash, true, 0)),
    )
    private val envelopes = FakeEnvelopeRepository(
        listOf(Envelope("e0", "g1", "Sin asignar", EnvelopeKind.System, 0, 0), Envelope("food", "g1", "Food", EnvelopeKind.Spending, 0, 0)),
    )
    private val tags = FakeTagRepository(listOf(Tag("t1", "g1", "Weekly")))
    private val members = FakeMemberRepository(listOf(Member("u1", "Ana", GroupRole.Owner)))
    private val handoff = MovementDeleteHandoff()

    private fun viewModel(id: String = "m1", source: MovementSource = MovementSource.Transaction) =
        MovementDetailViewModel("g1", id, source, detail, groups, accounts, envelopes, tags, members, handoff)
            .also { it.onEvent(MovementDetailEvent.Refresh) }

    @Test
    fun readsTheMovementWithTheNamesOfEverythingItPointsAt() {
        val state = viewModel().state.value

        assertFalse(state.isLoading)
        assertEquals("m1", state.movement?.id)
        assertEquals("EUR", state.currencyCode)
        assertEquals("Bank", state.account?.name)
        assertEquals("Food", state.envelope?.name)
        assertEquals(listOf("Weekly"), state.tags.map { it.name })
        assertEquals("Ana", state.authorName)
        assertEquals(MovementOrigin.Commitment("c1", "Rent"), state.origin)
        assertTrue(state.canEdit && state.canDuplicate && state.canDelete)
    }

    @Test
    fun anAccountTransferShowsBothAccountsAsOneUnsignedFigure() {
        val state = viewModel("m2", MovementSource.AccountTransfer).state.value

        assertTrue(state.isTransfer)
        assertEquals("Cash", state.counterAccount?.name)
        assertNull(state.envelope)
        assertTrue(state.canDuplicate)
    }

    @Test
    fun aVoidedOrUnknownMovementIsNotFound() {
        val state = viewModel("gone").state.value

        assertEquals(AppError.NotFound, state.error)
        assertNull(state.movement)
        assertFalse(state.isLoading)
    }

    @Test
    fun anAdjustmentCannotBeEditedOrDuplicatedButCanBeDeleted() {
        detail.rows = listOf(MovementWithOrigin(movement("m3", kind = MovementKind.Adjustment, envelope = null, tags = emptyList()), null))
        val state = viewModel("m3").state.value

        assertFalse(state.canEdit)
        assertFalse(state.canDuplicate)
        assertTrue(state.canDelete)
    }

    @Test
    fun aFrozenGroupIsReadOnly() {
        groups.groups = listOf(Group("g1", "Casa", "EUR", GroupRole.Owner, archivedAt = kotlin.time.Instant.parse("2026-11-01T00:00:00Z")))
        val state = viewModel().state.value

        assertFalse(state.canEdit)
        assertFalse(state.canDelete)
    }

    @Test
    fun deleteHandsTheMovementToTheScreenBelowOnce() {
        val viewModel = viewModel()

        viewModel.onEvent(MovementDetailEvent.DeleteClicked)
        viewModel.onEvent(MovementDetailEvent.DeleteClicked)

        assertEquals("m1", handoff.claim()?.id)
        // Taken once: a second screen finds nothing
        assertNull(handoff.claim())
    }

    @Test
    fun aFailedRefreshKeepsWhatIsOnScreen() {
        val viewModel = viewModel()
        detail.failure = AppError.Network

        viewModel.onEvent(MovementDetailEvent.Refresh)

        assertEquals("m1", viewModel.state.value.movement?.id)
        assertNull(viewModel.state.value.error)
    }
}

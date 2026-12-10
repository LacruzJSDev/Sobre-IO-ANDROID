package dev.lacruzjs.sobreio.ui.movements

import dev.lacruzjs.sobreio.domain.model.EnvelopeTotals
import dev.lacruzjs.sobreio.domain.model.MovementReport
import dev.lacruzjs.sobreio.domain.model.MovementTotals
import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.domain.model.Account
import dev.lacruzjs.sobreio.domain.model.AccountKind
import dev.lacruzjs.sobreio.domain.model.Group
import dev.lacruzjs.sobreio.domain.model.GroupRole
import dev.lacruzjs.sobreio.domain.model.Member
import dev.lacruzjs.sobreio.domain.model.Movement
import dev.lacruzjs.sobreio.domain.model.MovementCursor
import dev.lacruzjs.sobreio.domain.model.MovementKind
import dev.lacruzjs.sobreio.domain.model.cursor
import dev.lacruzjs.sobreio.domain.model.MovementSource
import dev.lacruzjs.sobreio.domain.model.MovementType
import dev.lacruzjs.sobreio.fake.FakeAccountRepository
import dev.lacruzjs.sobreio.fake.FakeCalendarRepository
import dev.lacruzjs.sobreio.fake.FakeEnvelopeRepository
import dev.lacruzjs.sobreio.fake.FakeGroupRepository
import dev.lacruzjs.sobreio.fake.FakeMemberRepository
import dev.lacruzjs.sobreio.fake.FakeMovementRepository
import dev.lacruzjs.sobreio.fake.FakeTagRepository
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.contribution_deleted
import dev.lacruzjs.sobreio.generated.resources.movement_deleted
import dev.lacruzjs.sobreio.testing.MainDispatcherTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class MovementsViewModelTest : MainDispatcherTest() {

    private val main = Account("a1", "g1", "Main", AccountKind.Bank, true, 0)
    private val savings = Account("a2", "g1", "Savings", AccountKind.Savings, true, 0)
    private val ana = Member("u1", "Ana", GroupRole.Owner)
    private val luis = Member("u2", "Luis", GroupRole.Member)

    private fun movement(index: Int, date: LocalDate = LocalDate(2026, 11, 14), amount: Long = -1000L) = Movement(
        id = "m$index", source = MovementSource.Transaction, accountId = "a1", counterAccountId = null, envelopeId = "e1",
        kind = MovementKind.Expense, amountCents = amount, date = date, notes = null, createdBy = "u1",
        createdAt = "2026-11-14T10:%02d:00+00:00".format(59 - index % 60),
    )

    private val ledger = FakeMovementRepository((1..3).map { movement(it) })
    private val groups = FakeGroupRepository(listOf(Group("g1", "Casa", "USD", role = GroupRole.Owner)))
    private val accounts = FakeAccountRepository(listOf(main, savings))
    private val members = FakeMemberRepository(listOf(ana, luis))
    private val calendar = FakeCalendarRepository()

    private fun viewModel(fixedAccountId: String? = null, fixedEnvelopeId: String? = null) = MovementsViewModel(
        groupId = "g1",
        fixedAccountId = fixedAccountId,
        fixedEnvelopeId = fixedEnvelopeId,
        movements = ledger,
        groups = groups,
        accounts = accounts,
        envelopes = FakeEnvelopeRepository(),
        members = members,
        tags = FakeTagRepository(),
        calendar = calendar,
    )

    private fun loaded(fixedAccountId: String? = null, fixedEnvelopeId: String? = null): MovementsViewModel =
        viewModel(fixedAccountId, fixedEnvelopeId).also { it.onEvent(MovementsEvent.Refresh) }

    @Test
    fun refreshLoadsTheFirstPageWithItsTotalAndTheNames() {
        val viewModel = loaded()

        val state = viewModel.state.value
        assertEquals(3, state.items.size)
        assertFalse(state.isLoading)
        assertFalse(state.hasMore)
        assertEquals("Casa", state.groupName)
        assertEquals("USD", state.currencyCode)
        assertTrue(state.canEdit)
        assertEquals(listOf("Main", "Savings"), state.accounts.map { it.name })
        assertEquals(2, state.members.size)
        assertEquals(SearchCallOf(MovementsViewModel.PAGE_SIZE, null), ledger.searches.last().let { SearchCallOf(it.limit, it.after) })
    }

    @Test
    fun anEnvelopeFixedByTheRouteIsAlwaysInTheFilter() {
        val viewModel = loaded(fixedEnvelopeId = "e1")

        assertEquals("e1", ledger.searches.last().filter.envelopeId)
        assertEquals("e1", viewModel.state.value.fixedEnvelopeId)
        assertFalse(viewModel.state.value.hasActiveFilters)

        viewModel.onEvent(MovementsEvent.ChipCleared(MovementsChip.Envelope))
        viewModel.onEvent(MovementsEvent.TypeSelected(MovementType.Income))
        viewModel.onEvent(MovementsEvent.ClearAllFilters)

        assertEquals("e1", ledger.searches.last().filter.envelopeId)
        assertEquals("e1", viewModel.state.value.filter.envelopeId)
        assertFalse(viewModel.state.value.hasActiveFilters)
    }

    private data class SearchCallOf(val limit: Int, val after: MovementCursor?)

    @Test
    fun anAccountFixedByTheRouteIsAlwaysInTheFilter() {
        val viewModel = loaded(fixedAccountId = "a1")

        assertEquals("a1", ledger.searches.last().filter.accountId)
        assertEquals(main, viewModel.state.value.fixedAccount)

        viewModel.onEvent(MovementsEvent.ChipCleared(MovementsChip.Account))
        viewModel.onEvent(MovementsEvent.TypeSelected(MovementType.Income))

        assertEquals("a1", ledger.searches.last().filter.accountId)
        assertTrue(viewModel.state.value.hasActiveFilters)
        viewModel.onEvent(MovementsEvent.ChipCleared(MovementsChip.Type))
        assertFalse(viewModel.state.value.hasActiveFilters)
    }

    @Test
    fun everyFilterGoesToTheRepository() {
        val viewModel = loaded()

        viewModel.onEvent(MovementsEvent.AccountSelected("a2"))
        viewModel.onEvent(MovementsEvent.EnvelopeSelected("e1"))
        viewModel.onEvent(MovementsEvent.TypeSelected(MovementType.Transfer))
        viewModel.onEvent(MovementsEvent.TagsApplied(setOf("t1", "t2")))
        viewModel.onEvent(MovementsEvent.PersonSelected("u2"))

        val filter = ledger.searches.last().filter
        assertEquals("a2", filter.accountId)
        assertEquals("e1", filter.envelopeId)
        assertEquals(MovementType.Transfer, filter.type)
        assertEquals(setOf("t1", "t2"), filter.tagIds)
        assertEquals("u2", filter.createdBy)
        assertTrue(viewModel.state.value.hasActiveFilters)
        assertEquals(MovementsSheet.None, viewModel.state.value.sheet)
    }

    @Test
    fun clearingAChipRemovesOnlyThatFilter() {
        val viewModel = loaded()
        viewModel.onEvent(MovementsEvent.AccountSelected("a2"))
        viewModel.onEvent(MovementsEvent.TypeSelected(MovementType.Expense))

        viewModel.onEvent(MovementsEvent.ChipCleared(MovementsChip.Account))

        val filter = ledger.searches.last().filter
        assertNull(filter.accountId)
        assertEquals(MovementType.Expense, filter.type)
    }

    @Test
    fun datePresetsBecomeInclusiveDates() {
        val viewModel = loaded()

        viewModel.onEvent(MovementsEvent.DatePresetSelected(DatePreset.PreviousPeriod))

        val filter = ledger.searches.last().filter
        assertEquals(LocalDate(2026, 10, 1), filter.from)
        assertEquals(LocalDate(2026, 10, 31), filter.to)
        assertEquals(DatePreset.PreviousPeriod, viewModel.state.value.datePreset)

        viewModel.onEvent(MovementsEvent.ChipCleared(MovementsChip.Dates))

        assertNull(ledger.searches.last().filter.from)
        assertNull(viewModel.state.value.datePreset)
    }

    @Test
    fun aCustomRangeOpensThePickerAndAppliesWhenChosen() {
        val viewModel = loaded()

        viewModel.onEvent(MovementsEvent.DatePresetSelected(DatePreset.Custom))
        assertTrue(viewModel.state.value.customRangeOpen)

        viewModel.onEvent(MovementsEvent.CustomRangeSelected(LocalDate(2026, 5, 1), LocalDate(2026, 5, 20)))

        assertFalse(viewModel.state.value.customRangeOpen)
        assertEquals(LocalDate(2026, 5, 1), ledger.searches.last().filter.from)
        assertEquals(LocalDate(2026, 5, 20), ledger.searches.last().filter.to)
        assertEquals(DatePreset.Custom, viewModel.state.value.datePreset)
    }

    @Test
    fun searchWaitsForTheTypingToPause() {
        val viewModel = loaded()
        val before = ledger.searches.size

        viewModel.onEvent(MovementsEvent.SearchOpened)
        viewModel.onEvent(MovementsEvent.SearchChanged("re"))
        testDispatcher.scheduler.advanceTimeBy(200)
        viewModel.onEvent(MovementsEvent.SearchChanged("rent"))
        testDispatcher.scheduler.advanceTimeBy(200)

        assertEquals(before, ledger.searches.size)
        assertEquals("rent", viewModel.state.value.searchText)

        testDispatcher.scheduler.advanceTimeBy(150)

        assertEquals(before + 1, ledger.searches.size)
        assertEquals("rent", ledger.searches.last().filter.query)
    }

    @Test
    fun closingTheSearchClearsTheTextAndTheQuery() {
        val viewModel = loaded()
        viewModel.onEvent(MovementsEvent.SearchOpened)
        viewModel.onEvent(MovementsEvent.SearchChanged("rent"))
        testDispatcher.scheduler.advanceTimeBy(400)
        assertEquals("rent", ledger.searches.last().filter.query)

        viewModel.onEvent(MovementsEvent.SearchClosed)

        assertFalse(viewModel.state.value.searchOpen)
        assertEquals("", viewModel.state.value.searchText)
        assertEquals("", ledger.searches.last().filter.query)
    }

    @Test
    fun closingTheSearchBeforeTheDebounceNeverAsks() {
        val viewModel = loaded()
        val before = ledger.searches.size
        viewModel.onEvent(MovementsEvent.SearchOpened)
        viewModel.onEvent(MovementsEvent.SearchChanged("rent"))

        viewModel.onEvent(MovementsEvent.SearchClosed)
        testDispatcher.scheduler.advanceTimeBy(1000)

        assertEquals(before, ledger.searches.size)
    }

    @Test
    fun pagesAreRequestedFromWhereTheLastEnded() {
        ledger.all = (1..120).map { movement(it) }
        val viewModel = loaded()
        assertEquals(50, viewModel.state.value.items.size)
        assertTrue(viewModel.state.value.hasMore)

        val lastOfFirstPage = viewModel.state.value.items.last()
        viewModel.onEvent(MovementsEvent.LoadMore)
        assertEquals(100, viewModel.state.value.items.size)
        assertEquals(lastOfFirstPage.cursor, ledger.searches.last().after)
        assertEquals(100, viewModel.state.value.items.map { it.id }.toSet().size)

        viewModel.onEvent(MovementsEvent.LoadMore)
        assertEquals(120, viewModel.state.value.items.size)
        assertFalse(viewModel.state.value.hasMore)

        val calls = ledger.searches.size
        viewModel.onEvent(MovementsEvent.LoadMore)
        assertEquals(calls, ledger.searches.size)
    }

    @Test
    fun aFullPageThatIsTheLastEndsTheList() {
        ledger.all = (1..MovementsViewModel.PAGE_SIZE).map { movement(it) }
        val viewModel = loaded()

        assertEquals(MovementsViewModel.PAGE_SIZE, viewModel.state.value.items.size)
        assertFalse(viewModel.state.value.hasMore)
        val calls = ledger.searches.size
        viewModel.onEvent(MovementsEvent.LoadMore)
        assertEquals(calls, ledger.searches.size)
    }

    @Test
    fun aFailedPageCanBeRetried() {
        ledger.all = (1..120).map { movement(it) }
        val viewModel = loaded()
        ledger.searchResult = Result.failure(AppError.Network)

        viewModel.onEvent(MovementsEvent.LoadMore)

        assertTrue(viewModel.state.value.loadMoreFailed)
        assertEquals(50, viewModel.state.value.items.size)

        ledger.searchResult = Result.success(Unit)
        viewModel.onEvent(MovementsEvent.RetryLoadMore)

        assertFalse(viewModel.state.value.loadMoreFailed)
        assertEquals(100, viewModel.state.value.items.size)
    }

    @Test
    fun aFailedFirstPageShowsTheError() {
        ledger.searchResult = Result.failure(AppError.Network)

        val viewModel = loaded()

        assertEquals(AppError.Network, viewModel.state.value.error)
        assertFalse(viewModel.state.value.isLoading)
    }

    @Test
    fun deleteHidesTheRowAndOnlyVoidsWhenTheSnackbarEnds() {
        val viewModel = loaded()

        viewModel.onEvent(MovementsEvent.DeleteClicked("m2"))

        assertEquals(listOf("m1", "m3"), viewModel.state.value.items.map { it.id })
        assertEquals(Res.string.movement_deleted, viewModel.state.value.undoMessage?.message)
        assertEquals(1000L, viewModel.state.value.undoMessage?.amountCents)
        assertTrue(ledger.voided.isEmpty())

        viewModel.onEvent(MovementsEvent.UndoExpired)

        assertEquals(listOf("m2"), ledger.voided)
        assertNull(viewModel.state.value.undoMessage)
    }

    @Test
    fun aDeleteMadeFromTheMovementDetailHidesTheRowWithItsUndoLikeASwipe() {
        val viewModel = loaded()
        val movement = viewModel.state.value.items.first { it.id == "m2" }

        viewModel.onEvent(MovementsEvent.DeleteRequested(movement))

        assertEquals(listOf("m1", "m3"), viewModel.state.value.items.map { it.id })
        assertEquals(Res.string.movement_deleted, viewModel.state.value.undoMessage?.message)
        assertTrue(ledger.voided.isEmpty())

        viewModel.onEvent(MovementsEvent.UndoClicked)

        assertEquals(listOf("m1", "m2", "m3"), viewModel.state.value.items.map { it.id })
        assertTrue(ledger.voided.isEmpty())
    }

    @Test
    fun theFirstRefreshBeforeAClaimedDeleteNeverMakesItFinal() {
        val viewModel = loaded()
        val movement = viewModel.state.value.items.first { it.id == "m2" }

        viewModel.onEvent(MovementsEvent.Refresh)
        viewModel.onEvent(MovementsEvent.DeleteRequested(movement))

        assertTrue(ledger.voided.isEmpty())
        assertEquals(Res.string.movement_deleted, viewModel.state.value.undoMessage?.message)
    }

    @Test
    fun undoBringsTheRowBackInPlaceAndNeverVoids() {
        val viewModel = loaded()
        viewModel.onEvent(MovementsEvent.DeleteClicked("m2"))

        viewModel.onEvent(MovementsEvent.UndoClicked)

        assertEquals(listOf("m1", "m2", "m3"), viewModel.state.value.items.map { it.id })
        assertTrue(ledger.voided.isEmpty())
    }

    @Test
    fun aSecondDeleteMakesTheFirstFinal() {
        val viewModel = loaded()
        viewModel.onEvent(MovementsEvent.DeleteClicked("m1"))

        viewModel.onEvent(MovementsEvent.DeleteClicked("m2"))

        assertEquals(listOf("m1"), ledger.voided)
        assertEquals(listOf("m3"), viewModel.state.value.items.map { it.id })
    }

    @Test
    fun changingTheFilterMakesAPendingDeleteFinalFirst() {
        val viewModel = loaded()
        viewModel.onEvent(MovementsEvent.DeleteClicked("m1"))

        viewModel.onEvent(MovementsEvent.TypeSelected(MovementType.Expense))

        assertEquals(listOf("m1"), ledger.voided)
        assertEquals(listOf("m2", "m3"), viewModel.state.value.items.map { it.id })
    }

    @Test
    fun aFailedVoidBringsTheRowBackWithTheError() {
        val viewModel = loaded()
        ledger.voidResult = Result.failure(AppError.Network)
        viewModel.onEvent(MovementsEvent.DeleteClicked("m2"))

        viewModel.onEvent(MovementsEvent.UndoExpired)

        assertEquals(listOf("m1", "m2", "m3"), viewModel.state.value.items.map { it.id })
        assertEquals(AppError.Network, viewModel.state.value.actionError)
    }

    @Test
    fun aRowAddedWhileScrollingDoesNotRepeatOrSkipTheNextPage() {
        ledger.all = (1..80).map { movement(it, date = LocalDate(2026, 11, 1 + (80 - it) / 4)) }
        val viewModel = loaded()
        // Someone else records a newer movement: by position the next page would repeat the 50th row
        ledger.all = listOf(movement(999, date = LocalDate(2026, 11, 30))) + ledger.all

        viewModel.onEvent(MovementsEvent.LoadMore)

        val ids = viewModel.state.value.items.map { it.id }
        assertEquals(80, ids.size)
        assertEquals(ids.size, ids.toSet().size)
        assertFalse("m999" in ids)
    }

    private fun transferLegs(): List<Movement> = listOf("a1" to -2500L, "a2" to 2500L).map { (account, amount) ->
        movement(9, amount = amount).copy(
            id = "t1",
            source = MovementSource.AccountTransfer,
            accountId = account,
            counterAccountId = if (account == "a1") "a2" else "a1",
            kind = if (amount < 0) MovementKind.TransferOut else MovementKind.TransferIn,
            envelopeId = null,
        )
    }

    @Test
    fun deletingOneSideOfAnAccountTransferHidesBothSides() {
        ledger.all = ledger.all + transferLegs()
        val viewModel = loaded()

        viewModel.onEvent(MovementsEvent.DeleteClicked("t1"))

        assertEquals(listOf("m1", "m2", "m3"), viewModel.state.value.items.map { it.id })
    }

    @Test
    fun undoingTheDeleteOfAnAccountTransferPutsBothSidesBackOnce() {
        ledger.all = ledger.all + transferLegs()
        val viewModel = loaded()
        val before = viewModel.state.value.items.map { it.id to it.accountId }

        viewModel.onEvent(MovementsEvent.DeleteClicked("t1"))
        viewModel.onEvent(MovementsEvent.UndoClicked)

        assertEquals(before, viewModel.state.value.items.map { it.id to it.accountId })
    }

    @Test
    fun aReloadWaitsForTheDeleteInsteadOfBringingTheRowBack() {
        val viewModel = loaded()
        viewModel.onEvent(MovementsEvent.DeleteClicked("m2"))
        ledger.voidGate = CompletableDeferred()

        // Coming back to the tab (or pulling to refresh) makes the delete final while the void is on its way
        viewModel.onEvent(MovementsEvent.Refresh)
        ledger.voidGate?.complete(Unit)

        assertEquals(listOf("m1", "m3"), viewModel.state.value.items.map { it.id })
    }

    @Test
    fun aFailedDeleteThatARefreshAlreadyBroughtBackIsNeverShownTwice() {
        val viewModel = loaded()
        viewModel.onEvent(MovementsEvent.DeleteClicked("m2"))
        ledger.voidResult = Result.failure(AppError.Network)
        ledger.voidGate = CompletableDeferred()

        viewModel.onEvent(MovementsEvent.Refresh)
        ledger.voidGate?.complete(Unit)

        val ids = viewModel.state.value.items.map { it.id }
        assertEquals(listOf("m1", "m2", "m3"), ids)
    }

    @Test
    fun theNextPageSkipsTheRowsAlreadyVoided() {
        ledger.all = (1..120).map { movement(it) }
        val viewModel = loaded()
        viewModel.onEvent(MovementsEvent.DeleteClicked("m1"))
        viewModel.onEvent(MovementsEvent.UndoExpired)

        viewModel.onEvent(MovementsEvent.LoadMore)

        // The next page starts after the last row read, whatever was voided before it
        assertEquals(99, viewModel.state.value.items.size)
        assertEquals(99, viewModel.state.value.items.map { it.id }.toSet().size)
    }

    @Test
    fun aContributionLegIsHiddenAndVoidedAsAPairOnlyWhenTheSnackbarEnds() {
        ledger.all = listOf(movement(1).copy(kind = MovementKind.GroupTransferOut), movement(2))
        val viewModel = loaded()

        viewModel.onEvent(MovementsEvent.DeleteClicked("m1"))

        assertEquals(listOf("m2"), viewModel.state.value.items.map { it.id })
        assertEquals(Res.string.contribution_deleted, viewModel.state.value.undoMessage?.message)
        assertTrue(ledger.voidedGroupTransfers.isEmpty())

        viewModel.onEvent(MovementsEvent.UndoExpired)

        assertEquals(listOf("m1"), ledger.voidedGroupTransfers)
        assertTrue(ledger.voided.isEmpty())
    }

    @Test
    fun undoKeepsTheContribution() {
        ledger.all = listOf(movement(1).copy(kind = MovementKind.GroupTransferIn), movement(2))
        val viewModel = loaded()
        viewModel.onEvent(MovementsEvent.DeleteClicked("m1"))

        viewModel.onEvent(MovementsEvent.UndoClicked)

        assertEquals(listOf("m1", "m2"), viewModel.state.value.items.map { it.id })
        assertTrue(ledger.voidedGroupTransfers.isEmpty())
    }

    @Test
    fun aRefusedContributionVoidBringsTheRowBackWithTheError() {
        ledger.all = listOf(movement(1).copy(kind = MovementKind.GroupTransferOut), movement(2))
        val viewModel = loaded()
        ledger.voidResult = Result.failure(AppError.BusinessRule("FZ016"))
        viewModel.onEvent(MovementsEvent.DeleteClicked("m1"))

        viewModel.onEvent(MovementsEvent.UndoExpired)

        assertEquals(listOf("m1", "m2"), viewModel.state.value.items.map { it.id })
        assertEquals(AppError.BusinessRule("FZ016"), viewModel.state.value.actionError)
    }

    @Test
    fun theNewAndEditButtonsOnlyNavigate() {
        val viewModel = loaded()

        viewModel.onEvent(MovementsEvent.NewClicked)
        viewModel.onEvent(MovementsEvent.EditClicked("m1", dev.lacruzjs.sobreio.domain.model.MovementSource.Transaction))

        assertEquals(MovementsSheet.None, viewModel.state.value.sheet)
    }

    @Test
    fun clearAllFiltersKeepsTheFixedAccountAndTheSearch() {
        val viewModel = loaded(fixedAccountId = "a1")
        viewModel.onEvent(MovementsEvent.TypeSelected(MovementType.Income))
        viewModel.onEvent(MovementsEvent.SearchChanged("rent"))
        testDispatcher.scheduler.advanceTimeBy(400)

        viewModel.onEvent(MovementsEvent.ClearAllFilters)

        val filter = ledger.searches.last().filter
        assertEquals("a1", filter.accountId)
        assertNull(filter.type)
        assertEquals("rent", filter.query)
    }

    @Test
    fun rowsAreGroupedByTheGroupsToday() {
        ledger.all = listOf(movement(1), movement(2, LocalDate(2026, 11, 13)))
        val viewModel = loaded()

        val sections = viewModel.state.value.sections

        assertEquals(listOf(DayRelative.Today, DayRelative.Yesterday), sections.map { it.relative })
    }

    @Test
    fun theOwnerNameIsKnownOnlyWithSeveralMembers() {
        members.members = listOf(ana)
        val viewModel = loaded()

        assertFalse(viewModel.state.value.hasSeveralMembers)
    }

    @Test
    fun theTabOpensOnThisPeriodWithItsNetCard() {
        ledger.totals = MovementTotals(inflowCents = 1_000, outflowCents = 4_500, netCents = -3_500, count = 3)
        val viewModel = loaded()

        val state = viewModel.state.value
        assertEquals(DatePreset.ThisPeriod, state.datePreset)
        assertEquals(LocalDate(2026, 11, 1), ledger.searches.first().filter.from)
        assertEquals(LocalDate(2026, 11, 30), ledger.totalsFilters.first().to)
        assertTrue(state.showsTotals)
    }

    @Test
    fun theListOfAnAccountOpensWithoutDates() {
        val viewModel = loaded(fixedAccountId = "a1")

        assertNull(viewModel.state.value.datePreset)
        assertNull(ledger.searches.first().filter.from)
    }

    @Test
    fun aFilterShowsTheDatabaseTotalsOfWhatItPicks() {
        ledger.totals = MovementTotals(inflowCents = 1_000, outflowCents = 4_500, netCents = -3_500, count = 3)
        val viewModel = loaded()
        assertTrue(viewModel.state.value.showsTotals)

        viewModel.onEvent(MovementsEvent.TagsApplied(setOf("t1")))

        assertEquals(setOf("t1"), ledger.totalsFilters.last().tagIds)
        assertTrue(viewModel.state.value.showsTotals)
        assertEquals(-3_500L, viewModel.state.value.totals?.netCents)
    }

    @Test
    fun theReportIsReadWhenItsPageOpens() {
        ledger.totals = MovementTotals(0, 100, -100, 1)
        ledger.report = MovementReport(emptyList(), listOf(EnvelopeTotals("e1", 0, 100, 1)))
        val viewModel = loaded(fixedAccountId = "a1")
        assertTrue(viewModel.state.value.showsTotals)
        assertNull(viewModel.state.value.report)

        viewModel.onEvent(MovementsEvent.ReportOpened)

        assertEquals("e1", viewModel.state.value.report?.envelopes?.single()?.envelopeId)
    }

    @Test
    fun aNewFilterWhoseFirstPageFailsNeverPassesTheOldRowsOffAsItsOwn() {
        ledger.totals = MovementTotals(0, 4_500, -4_500, 3)
        val viewModel = loaded()
        assertTrue(viewModel.state.value.rowsMatchFilter)
        ledger.searchResult = Result.failure(AppError.Network)

        viewModel.onEvent(MovementsEvent.TagsApplied(setOf("t1")))

        val state = viewModel.state.value
        assertFalse(state.rowsMatchFilter)
        assertEquals(AppError.Network, state.error)
        // The card would show the tag's figures next to the whole ledger's rows
        assertFalse(state.showsTotals)

        ledger.searchResult = Result.success(Unit)
        viewModel.onEvent(MovementsEvent.Refresh)

        assertTrue(viewModel.state.value.rowsMatchFilter)
        assertEquals(setOf("t1"), viewModel.state.value.shownFilter?.tagIds)
        assertTrue(viewModel.state.value.showsTotals)
    }

    @Test
    fun theOldFiltersRowsAreNeverPagedWithTheNewFilter() {
        ledger.all = (1..120).map { movement(it) }
        val viewModel = loaded()
        assertTrue(viewModel.state.value.hasMore)
        ledger.searchResult = Result.failure(AppError.Network)
        viewModel.onEvent(MovementsEvent.TagsApplied(setOf("t1")))
        val calls = ledger.searches.size

        viewModel.onEvent(MovementsEvent.LoadMore)

        assertEquals(calls, ledger.searches.size)
    }

    @Test
    fun choosingAFilterDropsThePreviousReport() {
        ledger.totals = MovementTotals(0, 100, -100, 1)
        ledger.report = MovementReport(emptyList(), listOf(EnvelopeTotals("e1", 0, 100, 1)))
        val viewModel = loaded(fixedAccountId = "a1")
        viewModel.onEvent(MovementsEvent.ReportOpened)
        ledger.searchResult = Result.failure(AppError.Network)

        viewModel.onEvent(MovementsEvent.TypeSelected(MovementType.Income))

        // The totals were read again for the new filter; the report is read when its page opens
        assertEquals(MovementType.Income, ledger.totalsFilters.last().type)
        assertNull(viewModel.state.value.report)
    }

    @Test
    fun aReadStartedBeforeTheDeleteDoesNotBringTheRowBackWhileUndoShows() {
        val viewModel = loaded()
        val gate = CompletableDeferred<Unit>()
        ledger.searchGate = gate
        viewModel.onEvent(MovementsEvent.Refresh)
        ledger.searchGate = null

        viewModel.onEvent(MovementsEvent.DeleteClicked("m2"))
        gate.complete(Unit)

        assertEquals(listOf("m1", "m3"), viewModel.state.value.items.map { it.id })
        assertTrue(viewModel.state.value.undoMessage != null)
    }

    @Test
    fun undoPutsTheRowBackExactlyOnceEvenAfterAReadThatStillHadIt() {
        val viewModel = loaded()
        val gate = CompletableDeferred<Unit>()
        ledger.searchGate = gate
        viewModel.onEvent(MovementsEvent.Refresh)
        ledger.searchGate = null
        viewModel.onEvent(MovementsEvent.DeleteClicked("m2"))
        gate.complete(Unit)

        viewModel.onEvent(MovementsEvent.UndoClicked)

        assertEquals(listOf("m1", "m2", "m3"), viewModel.state.value.items.map { it.id })
        assertTrue(ledger.voided.isEmpty())
    }

    @Test
    fun aFailedCommitRestoresTheRowAndLaterReadsKeepItOnce() {
        val viewModel = loaded()
        viewModel.onEvent(MovementsEvent.DeleteClicked("m2"))
        ledger.voidResult = Result.failure(AppError.Network)
        viewModel.onEvent(MovementsEvent.UndoExpired)
        assertEquals(listOf("m1", "m2", "m3"), viewModel.state.value.items.map { it.id })

        viewModel.onEvent(MovementsEvent.Refresh)

        assertEquals(listOf("m1", "m2", "m3"), viewModel.state.value.items.map { it.id })
    }
}

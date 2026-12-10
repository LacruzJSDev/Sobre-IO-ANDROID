package dev.lacruzjs.sobreio.ui.groupsummary

import dev.lacruzjs.sobreio.domain.model.AheadRange
import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.domain.model.Account
import dev.lacruzjs.sobreio.domain.model.AccountKind
import dev.lacruzjs.sobreio.domain.model.AccountShortfall
import dev.lacruzjs.sobreio.domain.model.CommitmentKind
import dev.lacruzjs.sobreio.domain.model.DueOccurrence
import dev.lacruzjs.sobreio.domain.model.Envelope
import dev.lacruzjs.sobreio.domain.model.EnvelopeKind
import dev.lacruzjs.sobreio.domain.model.BillPayment
import dev.lacruzjs.sobreio.domain.model.EnvelopeProgress
import dev.lacruzjs.sobreio.domain.model.PaymentState
import dev.lacruzjs.sobreio.domain.model.SpendingPace
import dev.lacruzjs.sobreio.domain.model.FreePoint
import dev.lacruzjs.sobreio.domain.model.GroupWarning
import dev.lacruzjs.sobreio.domain.model.ProgressState
import dev.lacruzjs.sobreio.domain.model.ProjectionPoint
import dev.lacruzjs.sobreio.domain.model.BoundaryCrossing
import dev.lacruzjs.sobreio.domain.model.TransferHint
import dev.lacruzjs.sobreio.domain.model.TransferSuggestion
import dev.lacruzjs.sobreio.fake.FakeAccountDetailRepository
import dev.lacruzjs.sobreio.fake.FakeAccountRepository
import dev.lacruzjs.sobreio.fake.FakeCalendarRepository
import dev.lacruzjs.sobreio.fake.FakeEnvelopeRepository
import dev.lacruzjs.sobreio.fake.FakeGroupSummaryRepository
import dev.lacruzjs.sobreio.testing.MainDispatcherTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GroupSummaryViewModelTest : MainDispatcherTest() {

    private val checking = Account("a1", "g1", "Checking", AccountKind.Bank, inEnvelopes = true, balanceCents = 500_000)
    private val unassigned = Envelope("e0", "g1", "Sin asignar", EnvelopeKind.System, 0, 100_000)
    private val bills = Envelope("e1", "g1", "Bills", EnvelopeKind.Spending, 0, 3_000)
    private val food = Envelope("e2", "g1", "Food", EnvelopeKind.Spending, 0, 20_000)

    private val summary = FakeGroupSummaryRepository()
    private val detail = FakeAccountDetailRepository()
    private val calendar = FakeCalendarRepository()
    private val accounts = FakeAccountRepository(listOf(checking))
    private val envelopes = FakeEnvelopeRepository(listOf(unassigned, bills, food))
    private val viewModel by lazy { GroupSummaryViewModel("g1", summary, detail, accounts, envelopes, calendar) }

    private fun due(id: String, kind: CommitmentKind = CommitmentKind.Expense, day: Int = 10, amount: Long = 5_000) =
        DueOccurrence(id, "v-$id", "Name $id", kind, LocalDate(2026, 11, day), amount, "a1", null, "e1", false)

    private fun loaded(canRecord: Boolean = true): GroupSummaryViewModel = viewModel.also {
        it.onEvent(GroupSummaryEvent.GroupLoaded("EUR", canRecord))
        it.onEvent(GroupSummaryEvent.Refresh)
    }

    private fun point(day: Int, free: Long) = FreePoint(LocalDate(2026, 11, day), free)

    @Test
    fun loadShowsTheOutlookFigures() {
        loaded()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(100_000, state.outlook?.freeTodayCents)
        assertEquals(80_000, state.outlook?.freeProjectedCents)
        assertEquals(LocalDate(2026, 11, 30), state.outlook?.periodEnd)
        assertEquals("EUR", state.currencyCode)
    }

    @Test
    fun theHeroCountsTheDaysLeftInThePeriod() {
        loaded()

        assertEquals(16, viewModel.state.value.daysLeft)
    }

    @Test
    fun noDaysAreLeftOnTheLastDay() {
        calendar.today = LocalDate(2026, 11, 30)
        loaded()

        assertEquals(0, viewModel.state.value.daysLeft)
    }

    @Test
    fun theProjectionRowsArriveSortedByDay() {
        summary.freeProjection = listOf(point(16, 90_000), point(14, 100_000), point(15, 100_000))
        loaded()

        assertEquals(listOf(14, 15, 16), viewModel.state.value.freeProjection.map { it.day.day })
        assertEquals(listOf("getFreeProjection(g1)"), summary.calls.filter { it.startsWith("getFreeProjection") }.distinct())
    }

    @Test
    fun aRefreshThatCannotReadTheChartKeepsTheLastOne() {
        summary.freeProjection = listOf(point(14, 100_000), point(30, 90_000))
        loaded()
        summary.projectionResult = Result.failure(AppError.Network)
        viewModel.onEvent(GroupSummaryEvent.Refresh)

        assertEquals(listOf(point(14, 100_000), point(30, 90_000)), viewModel.state.value.freeProjection)
        assertNull(viewModel.state.value.actionError)
    }

    @Test
    fun theLowestPointLooksOnlyAtTheCurrentPeriod() {
        summary.freeProjection = listOf(point(14, 100_000), point(20, -1_000), FreePoint(LocalDate(2026, 12, 1), -50_000))
        loaded()

        assertEquals(point(20, -1_000), viewModel.state.value.lowestPoint)
    }

    @Test
    fun theLowestPointIsTheSmallestRowWhenItGoesBelowZero() {
        summary.freeProjection = listOf(point(14, 100_000), point(18, -5_000), point(22, -9_000), point(30, -2_000))
        loaded()

        assertEquals(point(22, -9_000), viewModel.state.value.lowestPoint)
    }

    @Test
    fun noLowestPointWhenTheProjectionStaysAboveZero() {
        summary.freeProjection = listOf(point(14, 100_000), point(20, 40_000), point(30, 80_000))
        loaded()

        assertNull(viewModel.state.value.lowestPoint)
    }

    @Test
    fun noLowestPointWhenTodayIsAlreadyTheLowest() {
        summary.freeProjection = listOf(point(14, -9_000), point(20, -5_000), point(30, -5_000))
        loaded()

        assertNull(viewModel.state.value.lowestPoint)
    }

    @Test
    fun refreshingThePendingReadsOnlyTheBadgesDueDates() {
        val viewModel = loaded()
        summary.calls.clear()
        summary.pending = listOf(due("o1"), due("o2"))

        viewModel.onEvent(GroupSummaryEvent.RefreshPending)

        assertEquals(listOf("getPending(g1)"), summary.calls)
        assertEquals(2, viewModel.state.value.pendingCount)
    }

    @Test
    fun theReviewBadgeIsEmptyWithNothingPending() {
        loaded()

        assertEquals(0, viewModel.state.value.pendingCount)
    }

    @Test
    fun theReviewBadgeCountsThePendingButNotTheReceivingHalfOfAContribution() {
        summary.pending = listOf(due("c1", day = 5), due("c2", CommitmentKind.GroupTransferIn), due("c3", CommitmentKind.Income, day = 8))
        loaded()

        val state = viewModel.state.value
        assertEquals(2, state.pendingCount)
        assertEquals(listOf(-5_000L, 5_000L), state.pending.map { it.signedCents })
    }

    @Test
    fun reviewAndNavigationEventsChangeNothingInTheViewModel() {
        summary.pending = listOf(due("c1"))
        loaded()
        val before = viewModel.state.value

        viewModel.onEvent(GroupSummaryEvent.ReviewClicked)

        assertEquals(before, viewModel.state.value)
    }

    @Test
    fun nextMovementsAreReadFromTomorrowForThirtyDaysPastThePeriodEnd() {
        summary.upcoming = listOf(due("c9", day = 20))
        loaded()

        assertEquals(LocalDate(2026, 11, 15) to LocalDate(2026, 12, 14), summary.upcomingRange)
        assertEquals(listOf("c9"), viewModel.state.value.upcoming.map { it.commitmentId })
    }

    @Test
    fun nextMovementsShowTheFirstFourSoonestFirstWithoutTheReceivingHalfOfAContribution() {
        summary.upcoming = listOf(
            due("c5", day = 25), due("c1", day = 16), due("c2", CommitmentKind.GroupTransferIn, day = 17),
            due("c3", day = 18), due("c4", day = 20), due("c6", day = 28),
        )
        loaded()

        assertEquals(listOf("c1", "c3", "c4", "c5"), viewModel.state.value.upcoming.map { it.commitmentId })
    }

    @Test
    fun onTheLastDayOfThePeriodTheNextMovementsComeFromTheNextOne() {
        calendar.today = LocalDate(2026, 11, 30)
        loaded()

        assertEquals(LocalDate(2026, 12, 1) to LocalDate(2026, 12, 30), summary.upcomingRange)
    }

    @Test
    fun warningsComeFromEnvelopesAccountsAndCommitments() {
        envelopes.progress = listOf(EnvelopeProgress("e2", null, ProgressState.Overspent, -2_500, 0))
        summary.shortfalls = listOf(AccountShortfall("a1", 5_000, -5_000))
        detail.projection = listOf(
            ProjectionPoint(LocalDate(2026, 11, 14), 1_000, 0),
            ProjectionPoint(LocalDate(2026, 11, 22), -5_000, -6_000),
        )
        summary.outlook = summary.outlook.copy(committedShortfallCents = 7_000)
        loaded()

        assertEquals(
            listOf(
                GroupWarning.EnvelopeOverspent("e2", "Food", 2_500),
                GroupWarning.AccountShortfallOn("a1", "Checking", -5_000, LocalDate(2026, 11, 22)),
                GroupWarning.CommitmentsShortfall(7_000),
            ),
            viewModel.state.value.warnings,
        )
    }

    @Test
    fun anOverdueBillAndAnEnvelopeGoingFastAreToDoItemsThatOpenTheirEnvelope() {
        envelopes.progress = listOf(
            EnvelopeProgress(
                "e1", null, ProgressState.Reserving, 0, 3_000,
                payments = listOf(
                    BillPayment("Rent", LocalDate(2026, 11, 5), 90_000, PaymentState.Overdue),
                    BillPayment("Water", LocalDate(2026, 11, 20), 3_000, PaymentState.Reserved),
                ),
            ),
            EnvelopeProgress("e2", null, ProgressState.Remaining, 5_000, 20_000, pace = SpendingPace.Ahead),
        )
        loaded()

        assertEquals(
            listOf(
                GroupWarning.BillOverdue("e1", "Bills", "Rent", LocalDate(2026, 11, 5), 90_000),
                GroupWarning.EnvelopeFast("e2", "Food"),
            ),
            viewModel.state.value.warnings,
        )
    }

    @Test
    fun anOverspentEnvelopeIsNotAlsoListedAsGoingFast() {
        envelopes.progress = listOf(EnvelopeProgress("e2", null, ProgressState.Overspent, -2_500, 0, pace = SpendingPace.Ahead))
        loaded()

        assertEquals(listOf<GroupWarning>(GroupWarning.EnvelopeOverspent("e2", "Food", 2_500)), viewModel.state.value.warnings)
    }

    private val savings = Account("a2", "g1", "Savings", AccountKind.Savings, inEnvelopes = false, balanceCents = 900_000)
    private val cash = Account("a3", "g1", "Cash", AccountKind.Cash, inEnvelopes = true, balanceCents = 100_000)

    private fun shortfallOnChecking() {
        accounts.accounts = listOf(checking, savings, cash)
        summary.shortfalls = listOf(AccountShortfall("a1", 5_000, -5_000))
        detail.projection = listOf(
            ProjectionPoint(LocalDate(2026, 11, 14), 1_000, 0),
            ProjectionPoint(LocalDate(2026, 11, 22), -5_000, -6_000),
        )
    }

    @Test
    fun anAccountWarningCarriesTheSuggestionsOfThePlanForThatAccountOnly() {
        shortfallOnChecking()
        val fromCash = TransferSuggestion("a3", "a1", 3_000, LocalDate(2026, 11, 22), crossesBoundary = false)
        val fromSavings = TransferSuggestion("a2", "a1", 2_000, LocalDate(2026, 11, 22), crossesBoundary = true)
        val other = TransferSuggestion("a2", "a3", 9_000, LocalDate(2026, 11, 20), crossesBoundary = true)
        summary.transferPlan = listOf(fromCash, fromSavings, other)
        loaded()

        val warning = viewModel.state.value.warnings.filterIsInstance<GroupWarning.AccountShortfallOn>().single()
        assertEquals(
            listOf(
                TransferHint(fromCash, "Cash", null),
                // The receiver is inside the envelopes and the donor outside: the money enters the distribution
                TransferHint(fromSavings, "Savings", BoundaryCrossing.Enters),
            ),
            warning.hints,
        )
    }

    @Test
    fun aTransferOutOfTheEnvelopesLeavesTheDistribution() {
        accounts.accounts = listOf(checking.copy(inEnvelopes = false), cash)
        summary.shortfalls = listOf(AccountShortfall("a1", 5_000, -5_000))
        val suggestion = TransferSuggestion("a3", "a1", 5_000, LocalDate(2026, 11, 22), crossesBoundary = true)
        summary.transferPlan = listOf(suggestion)
        loaded()

        val warning = viewModel.state.value.warnings.filterIsInstance<GroupWarning.AccountShortfallOn>().single()
        assertEquals(listOf(TransferHint(suggestion, "Cash", BoundaryCrossing.Leaves)), warning.hints)
    }

    @Test
    fun theUncoveredPartHasNoSourceAccount() {
        shortfallOnChecking()
        val missing = TransferSuggestion(null, "a1", 1_500, LocalDate(2026, 11, 22), crossesBoundary = false)
        summary.transferPlan = listOf(missing)
        loaded()

        val warning = viewModel.state.value.warnings.filterIsInstance<GroupWarning.AccountShortfallOn>().single()
        assertEquals(listOf(TransferHint(missing, null, null)), warning.hints)
    }

    @Test
    fun aFailedPlanLeavesTheWarningWithoutSuggestions() {
        shortfallOnChecking()
        summary.transferPlanResult = Result.failure(AppError.Network)
        loaded()

        val warning = viewModel.state.value.warnings.filterIsInstance<GroupWarning.AccountShortfallOn>().single()
        assertTrue(warning.hints.isEmpty())
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun theTransferButtonIsHandledByTheRouteAndWritesNothing() {
        shortfallOnChecking()
        val suggestion = TransferSuggestion("a3", "a1", 3_000, LocalDate(2026, 11, 22), crossesBoundary = false)
        summary.transferPlan = listOf(suggestion)
        loaded()
        val before = viewModel.state.value

        viewModel.onEvent(GroupSummaryEvent.TransferClicked(suggestion))

        assertEquals(before, viewModel.state.value)
        assertTrue(summary.calls.none { it.startsWith("confirm") || it.startsWith("skip") || it.startsWith("void") })
    }

    @Test
    fun noWarningsWhenEverythingIsFine() {
        loaded()

        assertTrue(viewModel.state.value.warnings.isEmpty())
    }

    @Test
    fun failedLoadShowsTheErrorAndRetryReloads() {
        summary.outlookResult = Result.failure(AppError.Network)
        loaded()
        assertEquals(AppError.Network, viewModel.state.value.error)
        assertFalse(viewModel.state.value.isLoading)

        summary.outlookResult = null
        viewModel.onEvent(GroupSummaryEvent.Refresh)

        assertNull(viewModel.state.value.error)
        assertNotNull(viewModel.state.value.outlook)
    }

    @Test
    fun aFailedRefreshKeepsTheContentAndShowsTheError() {
        loaded()
        summary.outlookResult = Result.failure(AppError.Network)

        viewModel.onEvent(GroupSummaryEvent.Refresh)

        val state = viewModel.state.value
        assertNotNull(state.outlook)
        assertNull(state.error)
        assertEquals(AppError.Network, state.actionError)
    }

}

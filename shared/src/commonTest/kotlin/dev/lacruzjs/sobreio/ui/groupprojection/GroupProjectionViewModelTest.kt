package dev.lacruzjs.sobreio.ui.groupprojection

import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.domain.model.AheadRange
import dev.lacruzjs.sobreio.domain.model.FreePoint
import dev.lacruzjs.sobreio.domain.model.Group
import dev.lacruzjs.sobreio.fake.FakeCalendarRepository
import dev.lacruzjs.sobreio.fake.FakeGroupRepository
import dev.lacruzjs.sobreio.fake.FakeGroupSummaryRepository
import dev.lacruzjs.sobreio.testing.MainDispatcherTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GroupProjectionViewModelTest : MainDispatcherTest() {

    private val summary = FakeGroupSummaryRepository()
    private val calendar = FakeCalendarRepository()
    private val groups = FakeGroupRepository(listOf(Group("g1", "Home", "USD")))
    private val viewModel by lazy { GroupProjectionViewModel("g1", groups, summary, calendar) }

    private fun point(day: Int, free: Long) = FreePoint(LocalDate(2026, 11, day), free)

    @Test
    fun theCurrencyAndTodayComeFromTheGroup() {
        val state = viewModel.state.value

        assertFalse(state.isLoading)
        assertEquals("USD", state.currencyCode)
        assertEquals(LocalDate(2026, 11, 14), state.today)
    }

    @Test
    fun theProjectionRowsArriveSortedByDay() {
        summary.freeProjection = listOf(point(16, 90_000), point(14, 100_000), point(15, 100_000))

        assertEquals(listOf(14, 15, 16), viewModel.state.value.freeProjection.map { it.day.day })
    }

    @Test
    fun theProjectionLooksThreePeriodsAheadEvenOnTheLastDay() {
        calendar.today = LocalDate(2026, 11, 30)

        viewModel.state.value

        // Not just the last day of the period: November, December and January
        assertEquals(LocalDate(2027, 1, 31), summary.projectionUntil)
        assertEquals(listOf(LocalDate(2026, 12, 1), LocalDate(2027, 1, 1)), viewModel.state.value.periodStarts)
    }

    @Test
    fun theChipsReadTheProjectionAgain() {
        viewModel.onEvent(GroupProjectionEvent.AheadRangeSelected(AheadRange.OneYear))

        assertEquals(LocalDate(2027, 10, 31), summary.projectionUntil)
        assertEquals(AheadRange.OneYear, viewModel.state.value.aheadRange)
        assertFalse(viewModel.state.value.isChartLoading)
    }

    @Test
    fun aRangeThatCannotBeReadGoesBackToThePreviousOneWithoutAnError() {
        summary.freeProjection = listOf(point(14, 100_000), point(30, 90_000))
        viewModel.state.value
        summary.projectionResult = Result.failure(AppError.Network)

        viewModel.onEvent(GroupProjectionEvent.AheadRangeSelected(AheadRange.OneYear))

        val state = viewModel.state.value
        assertEquals(AheadRange.ThreePeriods, state.aheadRange)
        assertEquals(listOf(point(14, 100_000), point(30, 90_000)), state.freeProjection)
        assertFalse(state.isChartLoading)
        assertNull(state.actionError)
    }

    @Test
    fun withoutTheCalendarTheProjectionStopsAtTheEndOfThePeriod() {
        calendar.calendarResult = Result.failure(AppError.Network)

        viewModel.state.value

        assertNull(summary.projectionUntil)
        assertTrue(viewModel.state.value.periodStarts.isEmpty())
    }

    @Test
    fun aFirstLoadThatFailsShowsTheError() {
        summary.projectionResult = Result.failure(AppError.Network)

        assertEquals(AppError.Network, viewModel.state.value.error)
        assertTrue(viewModel.state.value.freeProjection.isEmpty())
    }

    @Test
    fun lookingAheadAsksTheDatabaseForThatDayAndClearingHidesIt() {
        val day = LocalDate(2026, 12, 31)
        summary.outlookUntil = summary.outlook.copy(periodEnd = day, freeProjectedCents = 12_300)

        viewModel.onEvent(GroupProjectionEvent.LookAheadSelected(day))

        assertTrue("getOutlookUntil($day)" in summary.calls)
        assertEquals(day, viewModel.state.value.lookAheadDay)
        assertEquals(12_300L, viewModel.state.value.lookAhead?.freeProjectedCents)

        viewModel.onEvent(GroupProjectionEvent.LookAheadCleared)

        assertNull(viewModel.state.value.lookAhead)
        assertNull(viewModel.state.value.lookAheadDay)
    }
}

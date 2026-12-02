package dev.lacruzjs.sobreio.domain.model

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChartWindowTest {

    private val today = LocalDate(2026, 11, 30)
    private val calendar = listOf(
        PeriodRange(LocalDate(2026, 10, 1), LocalDate(2026, 10, 31)),
        PeriodRange(LocalDate(2026, 11, 1), LocalDate(2026, 11, 30)),
        PeriodRange(LocalDate(2026, 12, 1), LocalDate(2026, 12, 31)),
        PeriodRange(LocalDate(2027, 1, 1), LocalDate(2027, 1, 31)),
    )

    @Test
    fun theStartIsTheRangeBackWhenThereIsOlderMoney() {
        assertEquals(LocalDate(2026, 8, 30), chartStart(today, PastRange.ThreeMonths, LocalDate(2025, 1, 1)))
    }

    @Test
    fun theStartIsTheFirstMovementWhenItIsLater() {
        assertEquals(LocalDate(2026, 11, 20), chartStart(today, PastRange.OneYear, LocalDate(2026, 11, 20)))
    }

    @Test
    fun withNoMoneyYetTheChartStartsToday() {
        assertEquals(today, chartStart(today, PastRange.ThreeMonths, null))
    }

    @Test
    fun theWindowEndsWithTheLastPeriodOfTheCalendar() {
        val window = chartWindow(today, PastRange.ThreeMonths, LocalDate(2026, 11, 20), calendar)

        assertEquals(LocalDate(2026, 11, 20), window.from)
        assertEquals(LocalDate(2027, 1, 31), window.until)
        // On the last day of the period the chart still looks two periods ahead: the bug of a single point is gone
        assertEquals(listOf(LocalDate(2026, 12, 1), LocalDate(2027, 1, 1)), window.periodStarts)
    }

    @Test
    fun aProjectionOnlyWindowStartsTodayAndMarksTheLaterPeriods() {
        val window = chartWindow(today, null, null, calendar)

        assertEquals(today, window.from)
        assertEquals(listOf(LocalDate(2026, 12, 1), LocalDate(2027, 1, 1)), window.periodStarts)
    }

    @Test
    fun withoutTheCalendarTheDatabaseKeepsItsDefaultEnd() {
        val window = chartWindow(today, PastRange.OneMonth, LocalDate(2020, 1, 1), emptyList())

        assertNull(window.until)
        assertEquals(emptyList(), window.periodStarts)
    }

    @Test
    fun theCalendarAsksOnePeriodPerMonthBackAndTheLaterOnesAhead() {
        assertEquals(4, calendarBefore(PastRange.ThreeMonths))
        assertEquals(0, calendarBefore(null))
        assertEquals(2, calendarAfter(AheadRange.ThreePeriods))
        assertEquals(11, calendarAfter(AheadRange.OneYear))
    }
}

package dev.lacruzjs.sobreio.domain.model

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** How far back a balance chart looks: [months] before the group's today, never before its first movement (D-59). */
enum class PastRange(val months: Int) { OneMonth(1), ThreeMonths(3), SixMonths(6), OneYear(12) }

/** How far ahead a projection looks: [periods] periods counting the current one (D-59). */
enum class AheadRange(val periods: Int) { ThreePeriods(3), SixPeriods(6), OneYear(12) }

/**
 * The days a chart spans: [from] (today for a projection only), [until] (null when the period calendar could not be read:
 * the database then stops at the end of the period, as it used to) and the first day of each period inside the range,
 * which the chart marks with a dotted line.
 */
data class ChartWindow(val from: LocalDate, val until: LocalDate?, val periodStarts: List<LocalDate>)

/**
 * The first day of a balance chart: [past] months before [today], but never before [historyStart], the first day with
 * money; before it the balance is only a line of zeros. With no money yet the chart starts today.
 */
fun chartStart(today: LocalDate, past: PastRange, historyStart: LocalDate?): LocalDate {
    val first = historyStart ?: return today
    return maxOf(today.minus(past.months, DateTimeUnit.MONTH), first).coerceAtMost(today)
}

/** The `period_calendar` arguments that cover [past] (null: no past) and [ahead]: one stored period per month, plus one. */
fun calendarBefore(past: PastRange?): Int = past?.let { it.months + 1 } ?: 0

fun calendarAfter(ahead: AheadRange): Int = ahead.periods - 1

/**
 * The window of a chart from what the database said: its start ([chartStart], or today without a past), the end of the
 * last period of [calendar] and the period starts strictly after the start and up to the end.
 */
fun chartWindow(
    today: LocalDate,
    past: PastRange?,
    historyStart: LocalDate?,
    calendar: List<PeriodRange>,
): ChartWindow {
    val from = past?.let { chartStart(today, it, historyStart) } ?: today
    val until = calendar.maxOfOrNull { it.end }?.takeIf { it >= today }
    val starts = calendar.map { it.start }.filter { it > from && (until == null || it <= until) }.sorted()
    return ChartWindow(from, until, starts)
}

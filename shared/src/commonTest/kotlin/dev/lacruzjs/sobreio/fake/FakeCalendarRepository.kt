package dev.lacruzjs.sobreio.fake

import dev.lacruzjs.sobreio.data.repository.CalendarRepository
import dev.lacruzjs.sobreio.domain.model.DateContext
import dev.lacruzjs.sobreio.domain.model.GroupPeriod
import dev.lacruzjs.sobreio.domain.model.PeriodRange
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** The group's calendar for tests: today is 14 Nov 2026 in a November period. Set the `*Result` fields to script failures. */
class FakeCalendarRepository : CalendarRepository {

    val calls = mutableListOf<String>()

    var today = LocalDate(2026, 11, 14)
    var period = PeriodRange(LocalDate(2026, 11, 1), LocalDate(2026, 11, 30))
    var previousPeriod: PeriodRange? = PeriodRange(LocalDate(2026, 10, 1), LocalDate(2026, 10, 31))
    var periods = listOf(
        GroupPeriod("p2", LocalDate(2026, 11, 1), LocalDate(2026, 11, 30)),
        GroupPeriod("p1", LocalDate(2026, 10, 1), LocalDate(2026, 10, 31)),
    )

    var todayResult: Result<LocalDate>? = null
    var contextResult: Result<DateContext>? = null

    override suspend fun getToday(groupId: String): Result<LocalDate> {
        calls += "getToday($groupId)"
        return todayResult ?: Result.success(today)
    }

    override suspend fun getCurrentPeriod(groupId: String): Result<PeriodRange> = Result.success(period)

    override suspend fun getDateContext(groupId: String): Result<DateContext> =
        contextResult ?: Result.success(DateContext(today, period, previousPeriod))

    override suspend fun getPeriods(groupId: String, limit: Int): Result<List<GroupPeriod>> = Result.success(periods.take(limit))

    var calendarResult: Result<List<PeriodRange>>? = null

    /** The `before` and `after` of the last calendar read. */
    var calendarArgs: Pair<Int, Int>? = null

    /** Stored past periods from [periods], the current [period] and [after] monthly periods after it. */
    override suspend fun getPeriodCalendar(groupId: String, before: Int, after: Int): Result<List<PeriodRange>> {
        calls += "getPeriodCalendar($before, $after)"
        calendarArgs = before to after
        calendarResult?.let { return it }
        val past = periods.map { PeriodRange(it.start, it.end) }.filter { it.end < period.start }.sortedBy { it.start }.takeLast(before)
        val next = (1..after).map { k ->
            val start = period.start.plus(k, DateTimeUnit.MONTH)
            PeriodRange(start, start.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY))
        }
        return Result.success(past + period + next)
    }
}

package dev.lacruzjs.sobreio.data.remote.mapper

import dev.lacruzjs.sobreio.data.remote.dto.EnvelopeDto
import dev.lacruzjs.sobreio.data.remote.dto.EnvelopeProgressDto
import dev.lacruzjs.sobreio.data.remote.dto.EnvelopeStyleDto
import dev.lacruzjs.sobreio.data.remote.dto.EnvelopesSummaryDto
import dev.lacruzjs.sobreio.domain.model.Envelope
import dev.lacruzjs.sobreio.domain.model.EnvelopeKind
import dev.lacruzjs.sobreio.domain.model.BillPayment
import dev.lacruzjs.sobreio.domain.model.Contribution
import dev.lacruzjs.sobreio.domain.model.EnvelopeProgress
import dev.lacruzjs.sobreio.domain.model.PaymentState
import dev.lacruzjs.sobreio.domain.model.SpendingPace
import dev.lacruzjs.sobreio.domain.model.EnvelopePurpose
import dev.lacruzjs.sobreio.domain.model.ProgressState
import dev.lacruzjs.sobreio.domain.model.EnvelopeSummary
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EnvelopeMapperTest {

    @Test
    fun mapsARowOfTheBalancesView() {
        val dto = EnvelopeDto("e1", "g1", "Food", "spending", monthlyTarget = 20000, balance = -500)

        assertEquals(Envelope("e1", "g1", "Food", EnvelopeKind.Spending, 20000, -500), dto.toDomain())
    }

    @Test
    fun joinsTheColourIconHolderAndArchiveDateOfTheRow() {
        val dto = EnvelopeDto("e1", "g1", "Food", "spending", ownerUserId = "u2", archivedAt = "2026-11-01T10:00:00Z")
        val envelope = dto.toDomain(EnvelopeStyleDto("e1", color = "#4F7A5A", icon = "groceries"))

        assertEquals("#4F7A5A", envelope?.color)
        assertEquals("groceries", envelope?.icon)
        assertEquals("u2", envelope?.ownerUserId)
        assertEquals(true, envelope?.isArchived)
    }

    @Test
    fun theSystemEnvelopeIsDetectedByItsKind() {
        val dto = EnvelopeDto("e0", "g1", "Sin asignar", "system", balance = 1000)

        assertEquals(EnvelopeKind.System, dto.toDomain()?.kind)
    }

    @Test
    fun externalAndUnknownKindsAreFilteredOut() {
        assertNull(EnvelopeDto("e2", "g1", "Fuera de sobres", "external").toDomain())
        assertNull(EnvelopeDto("e3", "g1", "X", "future_kind").toDomain())
    }

    @Test
    fun kindsRoundTripThroughTheirDatabaseValue() {
        EnvelopeKind.entries.forEach { assertEquals(it, it.toDbValue().toEnvelopeKind()) }
        assertEquals("saving", EnvelopeKind.Saving.toDbValue())
    }

    @Test
    fun summaryComesFromTheFunctionAndDefaultsToZero() {
        val dto = EnvelopesSummaryDto(
            unassigned = -100, inEnvelopesTotal = 900, dueThisPeriod = 500, reservedLater = 300, otherAssigned = 200,
            overspent = 50, coveredOn = "2026-11-28", coveringIncome = 4500,
        )
        assertEquals(
            EnvelopeSummary(-100, 900, 500, 300, 200, 50, LocalDate(2026, 11, 28), 4500),
            dto.toSummary(),
        )
        assertEquals(EnvelopeSummary(), (null as EnvelopesSummaryDto?).toSummary())
    }

    @Test
    fun theTypeComesFromTheEnvelopesTable() {
        val dto = EnvelopeDto("e1", "g1", "Utilities", "spending")

        assertEquals(EnvelopePurpose.Bills, dto.toDomain(EnvelopeStyleDto("e1", purpose = "bills"))?.purpose)
        assertNull(dto.toDomain(EnvelopeStyleDto("e1"))?.purpose)
        assertNull(dto.toDomain(EnvelopeStyleDto("e1", purpose = "from_the_future"))?.purpose)
    }

    @Test
    fun purposesRoundTripThroughTheirDatabaseValue() {
        EnvelopePurpose.entries.forEach { assertEquals(it, it.toDbValue().toEnvelopePurpose()) }
        assertEquals("bills", EnvelopePurpose.Bills.toDbValue())
        assertEquals("monthly", EnvelopePurpose.Monthly.toDbValue())
        assertNull(null.toEnvelopePurpose())
    }

    @Test
    fun everyProgressStateIsMappedAndAnUnknownOneHasNoBar() {
        val expected = mapOf(
            "remaining" to ProgressState.Remaining,
            "reserving" to ProgressState.Reserving,
            "paid" to ProgressState.Paid,
            "contributing" to ProgressState.Contributing,
            "overspent" to ProgressState.Overspent,
            "none" to ProgressState.None,
            "something_new" to ProgressState.None,
        )
        expected.forEach { (text, state) -> assertEquals(state, text.toProgressState()) }
    }

    @Test
    fun aProgressRowOfTheFunctionIsDecodedWithItsDates() {
        val dto = Json.decodeFromString<EnvelopeProgressDto>(
            """{"envelope_id":"e1","purpose":"bills","state":"reserving","current":3000,"goal":9000,""" +
                """"next_due":"2026-12-05","paid_on":null,"pending":2,"following_due":"2027-03-19"}""",
        )

        assertEquals(
            EnvelopeProgress("e1", EnvelopePurpose.Bills, ProgressState.Reserving, 3000, 9000, LocalDate(2026, 12, 5), null, 2, LocalDate(2027, 3, 19)),
            dto.toDomain(),
        )
    }

    @Test
    fun aMonthlyRowCarriesSpentBudgetPaceAndDailyLeft() {
        val progress = Json.decodeFromString<EnvelopeProgressDto>(
            """{"envelope_id":"e1","purpose":"monthly","state":"remaining","current":4000,"goal":10000,""" +
                """"spent_cents":6000,"budget_cents":10000,"elapsed_fraction":0.4333,"pace":"ahead","daily_left_cents":250,""" +
                """"payments":null,"contributions":null}""",
        ).toDomain()

        assertEquals(6000L, progress.spentCents)
        assertEquals(10000L, progress.budgetCents)
        assertEquals(0.4333f, progress.elapsedFraction)
        assertEquals(SpendingPace.Ahead, progress.pace)
        assertEquals(250L, progress.dailyLeftCents)
        assertNull(progress.payments)
        assertNull(progress.contributions)
    }

    @Test
    fun aBillsRowListsItsPaymentsAndAnUnknownStateIsTheQuietestOne() {
        val progress = Json { ignoreUnknownKeys = true }.decodeFromString<EnvelopeProgressDto>(
            """{"envelope_id":"e2","purpose":"bills","state":"reserving","current":0,"goal":0,"payments":[""" +
                """{"commitment_id":"c1","name":"Internet","due":"2026-12-03","amount_cents":3500,"state":"overdue"},""" +
                """{"commitment_id":"c2","name":"Gym","due":"2026-12-20","amount_cents":2000,"state":"reserved"},""" +
                """{"commitment_id":"c3","name":"Seguro","due":"2026-12-28","amount_cents":9000,"state":"brand_new"}]}""",
        ).toDomain()

        assertEquals(
            listOf(
                BillPayment("Internet", LocalDate(2026, 12, 3), 3500, PaymentState.Overdue, "c1"),
                BillPayment("Gym", LocalDate(2026, 12, 20), 2000, PaymentState.Reserved, "c2"),
                BillPayment("Seguro", LocalDate(2026, 12, 28), 9000, PaymentState.Later, "c3"),
            ),
            progress.payments,
        )
        assertNull(progress.pace)
    }

    @Test
    fun aSavingsRowListsItsPeriodsAndAnUnknownPaceIsDropped() {
        val progress = Json.decodeFromString<EnvelopeProgressDto>(
            """{"envelope_id":"e3","purpose":"savings","state":"contributing","pace":"warp","contributions":[""" +
                """{"period_start":"2026-11-01","contributed_cents":0},{"period_start":"2026-12-01","contributed_cents":15000}]}""",
        ).toDomain()

        assertEquals(
            listOf(Contribution(LocalDate(2026, 11, 1), 0), Contribution(LocalDate(2026, 12, 1), 15000)),
            progress.contributions,
        )
        assertNull(progress.pace)
    }

    @Test
    fun theBarFillIsOnlyAClampOfTheTwoFigures() {
        fun fraction(state: ProgressState, current: Long, goal: Long) =
            EnvelopeProgress("e", null, state, current, goal).fraction

        assertEquals(0.25f, fraction(ProgressState.Remaining, 250, 1000))
        assertEquals(1f, fraction(ProgressState.Contributing, 7000, 5000))
        assertEquals(0f, fraction(ProgressState.Remaining, -50, 1000))
        assertEquals(0f, fraction(ProgressState.Reserving, 100, 0))
        assertEquals(1f, fraction(ProgressState.Paid, 0, 0))
        assertEquals(1f, fraction(ProgressState.Overspent, -300, 0))
    }
}

package dev.lacruzjs.sobreio.ui.accountstotal

import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.domain.model.AheadRange
import dev.lacruzjs.sobreio.domain.model.Account
import dev.lacruzjs.sobreio.domain.model.AccountKind
import dev.lacruzjs.sobreio.domain.model.AccountsSummary
import dev.lacruzjs.sobreio.domain.model.BalancePoint
import dev.lacruzjs.sobreio.domain.model.Group
import dev.lacruzjs.sobreio.domain.model.PastRange
import dev.lacruzjs.sobreio.fake.FakeAccountRepository
import dev.lacruzjs.sobreio.fake.FakeCalendarRepository
import dev.lacruzjs.sobreio.fake.FakeGroupRepository
import dev.lacruzjs.sobreio.testing.MainDispatcherTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class AccountsTotalViewModelTest : MainDispatcherTest() {

    private val repository = FakeAccountRepository(listOf(Account("1", "g1", "Bank", AccountKind.Bank, true, 100_000)))
        .also { it.summary = AccountsSummary(totalCents = 105_000, inEnvelopesCents = 105_000, outsideCents = 0) }
    private val calendar = FakeCalendarRepository()
    private val groups = FakeGroupRepository(listOf(Group("g1", "Home", "USD")))
    private val viewModel by lazy { AccountsTotalViewModel("g1", groups, repository, calendar) }

    @Test
    fun theTotalAndTheCurrencyComeFromTheDatabase() {
        val state = viewModel.state.value

        assertFalse(state.isLoading)
        assertEquals("USD", state.currencyCode)
        assertEquals(105_000, state.totalCents)
    }

    @Test
    fun theChartStartsAtTheFirstMovementAndLooksThreePeriodsAhead() {
        repository.historyStart = LocalDate(2026, 11, 2)
        val ahead = listOf(BalancePoint(LocalDate(2026, 11, 14), 105_000), BalancePoint(LocalDate(2027, 1, 31), 120_000))
        repository.balanceProjection = ahead

        val state = viewModel.state.value

        assertEquals(LocalDate(2026, 11, 2) to LocalDate(2026, 11, 14), repository.seriesRange)
        // The current period (November) and two more
        assertEquals(LocalDate(2027, 1, 31), repository.projectionUntil)
        assertEquals(ahead, state.balanceProjection)
        assertEquals(listOf(LocalDate(2026, 12, 1), LocalDate(2027, 1, 1)), state.periodStarts)
    }

    @Test
    fun theChipsReadTheChartAgainForTheChosenRange() {
        viewModel.state.value
        viewModel.onEvent(AccountsTotalEvent.AheadRangeSelected(AheadRange.SixPeriods))
        viewModel.onEvent(AccountsTotalEvent.PastRangeSelected(PastRange.OneYear))

        assertEquals(LocalDate(2027, 4, 30), repository.projectionUntil)
        assertEquals(LocalDate(2025, 11, 14) to LocalDate(2026, 11, 14), repository.seriesRange)
        assertFalse(viewModel.state.value.isChartLoading)
        assertEquals(AheadRange.SixPeriods, viewModel.state.value.aheadRange)
    }

    @Test
    fun withoutTheFirstMovementTheChartLooksTheWholeRangeBack() {
        repository.historyStartResult = Result.failure(AppError.Network)

        viewModel.state.value

        assertEquals(LocalDate(2026, 8, 14) to LocalDate(2026, 11, 14), repository.seriesRange)
    }

    @Test
    fun aFailedProjectionKeepsThePast() {
        val series = listOf(BalancePoint(LocalDate(2026, 8, 14), 90_000), BalancePoint(LocalDate(2026, 11, 14), 105_000))
        repository.balanceSeries = series
        repository.balanceProjectionResult = Result.failure(AppError.Network)

        val state = viewModel.state.value

        assertEquals(series, state.balanceSeries)
        assertEquals(emptyList(), state.balanceProjection)
        assertNull(state.error)
    }
}

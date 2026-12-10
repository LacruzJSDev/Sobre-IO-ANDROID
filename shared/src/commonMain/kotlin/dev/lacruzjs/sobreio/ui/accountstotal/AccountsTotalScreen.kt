package dev.lacruzjs.sobreio.ui.accountstotal

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.intl.Locale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.accounts_hero_chart_description
import dev.lacruzjs.sobreio.generated.resources.accounts_total
import dev.lacruzjs.sobreio.generated.resources.action_retry
import dev.lacruzjs.sobreio.generated.resources.chart_table_balance
import dev.lacruzjs.sobreio.ui.components.CardPage
import dev.lacruzjs.sobreio.ui.components.DetailSkeleton
import dev.lacruzjs.sobreio.ui.components.EmptyState
import dev.lacruzjs.sobreio.ui.components.SoftTile
import dev.lacruzjs.sobreio.ui.components.charts.ChartRangeChips
import dev.lacruzjs.sobreio.ui.components.charts.ChartTable
import dev.lacruzjs.sobreio.ui.components.charts.ChartTableRow
import dev.lacruzjs.sobreio.ui.components.charts.DayLineChart
import dev.lacruzjs.sobreio.ui.components.charts.LineChartPoint
import dev.lacruzjs.sobreio.ui.error.messageRes
import dev.lacruzjs.sobreio.ui.format.formatDate
import dev.lacruzjs.sobreio.ui.format.formatDayMonth
import dev.lacruzjs.sobreio.ui.format.formatMoney
import dev.lacruzjs.sobreio.ui.realtime.RefreshOnRemoteChange
import dev.lacruzjs.sobreio.ui.theme.MoneyRole
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The page the Accounts tab's hero card opens ([dev.lacruzjs.sobreio.navigation.AccountsTotal]): the total in accounts over
 * time. [onBack] is null when a tablet shows it by default beside the tab.
 */
@Composable
fun AccountsTotalRoute(
    groupId: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    viewModel: AccountsTotalViewModel = koinViewModel { parametersOf(groupId) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onEvent(AccountsTotalEvent.Refresh) }
    RefreshOnRemoteChange { viewModel.onEvent(AccountsTotalEvent.Refresh) }
    AccountsTotalScreen(state = state, onEvent = viewModel::onEvent, onBack = onBack, modifier = modifier)
}

@Composable
fun AccountsTotalScreen(
    state: AccountsTotalUiState,
    onEvent: (AccountsTotalEvent) -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val languageTag = Locale.current.toLanguageTag()
    CardPage(
        title = stringResource(Res.string.accounts_total),
        onBack = onBack,
        modifier = modifier,
        isRefreshing = state.isRefreshing,
    ) {
        val today = state.today
        // The past ends today and the projection starts today: today's point is drawn once
        val chartPoints = remember(state.balanceSeries, state.balanceProjection) {
            (state.balanceSeries + state.balanceProjection.filter { p -> state.balanceSeries.none { it.day == p.day } })
                .sortedBy { it.day }
        }
        when {
            state.isLoading -> DetailSkeleton()
            state.error != null -> EmptyState(message = stringResource(state.error.messageRes())) {
                TextButton(onClick = { onEvent(AccountsTotalEvent.Refresh) }) { Text(stringResource(Res.string.action_retry)) }
            }
            today != null && chartPoints.size > 1 -> {
                val points = chartPoints.map { LineChartPoint(it.day.toEpochDays(), it.balanceCents) }
                val starts = state.periodStarts.map { it.toEpochDays() }
                val todayCents = chartPoints.lastOrNull { it.day <= today }?.balanceCents ?: state.totalCents
                val description = stringResource(
                    Res.string.accounts_hero_chart_description,
                    formatDayMonth(chartPoints.first().day, languageTag),
                    formatDayMonth(chartPoints.last().day, languageTag),
                    formatMoney(chartPoints.first().balanceCents, state.currencyCode, languageTag),
                    formatMoney(todayCents, state.currencyCode, languageTag),
                    formatMoney(chartPoints.last().balanceCents, state.currencyCode, languageTag),
                )
                ChartRangeChips(
                    past = state.pastRange,
                    onPastSelected = { onEvent(AccountsTotalEvent.PastRangeSelected(it)) },
                    ahead = state.aheadRange,
                    onAheadSelected = { onEvent(AccountsTotalEvent.AheadRangeSelected(it)) },
                )
                SoftTile(modifier = Modifier.alpha(if (state.isChartLoading) 0.5f else 1f)) {
                    DayLineChart(
                        points = points,
                        todayX = today.toEpochDays(),
                        seriesLabel = stringResource(Res.string.chart_table_balance),
                        currencyCode = state.currencyCode,
                        languageTag = languageTag,
                        contentDescription = description,
                        periodStarts = starts,
                    )
                }
                ChartTable(
                    columns = listOf(stringResource(Res.string.chart_table_balance)),
                    rows = chartPoints.asReversed().map { ChartTableRow(formatDate(it.day, languageTag), listOf(it.balanceCents)) },
                    currencyCode = state.currencyCode,
                    role = MoneyRole.Balance,
                )
            }
        }
    }
}

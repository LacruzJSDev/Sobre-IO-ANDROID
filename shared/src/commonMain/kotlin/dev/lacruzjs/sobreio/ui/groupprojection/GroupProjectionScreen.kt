package dev.lacruzjs.sobreio.ui.groupprojection

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.intl.Locale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.action_retry
import dev.lacruzjs.sobreio.generated.resources.chart_table_free
import dev.lacruzjs.sobreio.generated.resources.group_hero_chart_description
import dev.lacruzjs.sobreio.generated.resources.group_hero_free_end
import dev.lacruzjs.sobreio.generated.resources.balance_on_day_choose
import dev.lacruzjs.sobreio.generated.resources.group_hero_note_commitments
import dev.lacruzjs.sobreio.generated.resources.group_hero_note_contributions
import dev.lacruzjs.sobreio.generated.resources.group_hero_note_income
import dev.lacruzjs.sobreio.generated.resources.group_look_ahead_free_on
import dev.lacruzjs.sobreio.generated.resources.group_look_ahead_note
import dev.lacruzjs.sobreio.generated.resources.group_look_ahead_targets
import dev.lacruzjs.sobreio.generated.resources.group_look_ahead_title
import dev.lacruzjs.sobreio.generated.resources.group_summary_free_today
import dev.lacruzjs.sobreio.generated.resources.outlook_until_label
import dev.lacruzjs.sobreio.ui.components.DateFormTile
import dev.lacruzjs.sobreio.ui.components.FormSection
import dev.lacruzjs.sobreio.ui.components.StatCard
import dev.lacruzjs.sobreio.ui.components.StatRow
import dev.lacruzjs.sobreio.ui.components.CardPage
import dev.lacruzjs.sobreio.ui.components.DetailSkeleton
import dev.lacruzjs.sobreio.ui.components.EmptyState
import dev.lacruzjs.sobreio.ui.components.ErrorText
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
 * The page the Group tab's hero card opens ([dev.lacruzjs.sobreio.navigation.GroupProjection]): the projection of "Free at
 * the end of the period", its table and "Look ahead". [onBack] is null when a tablet shows it by default beside the tab.
 */
@Composable
fun GroupProjectionRoute(
    groupId: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    viewModel: GroupProjectionViewModel = koinViewModel { parametersOf(groupId) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Read each time the page is shown and on a change made elsewhere, like every screen; a load still running is kept
    LaunchedEffect(Unit) { viewModel.onEvent(GroupProjectionEvent.Refresh) }
    RefreshOnRemoteChange { viewModel.onEvent(GroupProjectionEvent.Refresh) }
    GroupProjectionScreen(state = state, onEvent = viewModel::onEvent, onBack = onBack, modifier = modifier)
}

@Composable
fun GroupProjectionScreen(
    state: GroupProjectionUiState,
    onEvent: (GroupProjectionEvent) -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val languageTag = Locale.current.toLanguageTag()
    CardPage(
        title = stringResource(Res.string.group_hero_free_end),
        onBack = onBack,
        modifier = modifier,
        isRefreshing = state.isRefreshing,
    ) {
        val today = state.today
        when {
            state.isLoading -> DetailSkeleton()
            state.error != null -> EmptyState(message = stringResource(state.error.messageRes())) {
                TextButton(onClick = { onEvent(GroupProjectionEvent.Refresh) }) { Text(stringResource(Res.string.action_retry)) }
            }
            else -> {
                ErrorText(state.actionError)
                if (state.freeProjection.isNotEmpty() && today != null) {
                    val points = state.freeProjection.map { LineChartPoint(it.day.toEpochDays(), it.freeCents) }
                    val starts = state.periodStarts.map { it.toEpochDays() }
                    val first = state.freeProjection.first()
                    val last = state.freeProjection.last()
                    val description = stringResource(
                        Res.string.group_hero_chart_description,
                        formatDayMonth(first.day, languageTag),
                        formatDayMonth(last.day, languageTag),
                        formatMoney(first.freeCents, state.currencyCode, languageTag),
                        formatMoney(last.freeCents, state.currencyCode, languageTag),
                    )
                    ChartRangeChips(
                        past = null,
                        onPastSelected = {},
                        ahead = state.aheadRange,
                        onAheadSelected = { onEvent(GroupProjectionEvent.AheadRangeSelected(it)) },
                    )
                    SoftTile(modifier = Modifier.alpha(if (state.isChartLoading) 0.5f else 1f)) {
                        DayLineChart(
                            points = points,
                            todayX = today.toEpochDays(),
                            seriesLabel = stringResource(Res.string.chart_table_free),
                            currencyCode = state.currencyCode,
                            languageTag = languageTag,
                            contentDescription = description,
                            periodStarts = starts,
                        )
                    }
                    // One row per day of up to a year would bury the changes: the first day and each day the figure moves
                    val changes = state.freeProjection.filterIndexed { i, p -> i == 0 || p.freeCents != state.freeProjection[i - 1].freeCents }
                    ChartTable(
                        columns = listOf(stringResource(Res.string.chart_table_free)),
                        rows = changes.map { ChartTableRow(formatDate(it.day, languageTag), listOf(it.freeCents)) },
                        currencyCode = state.currencyCode,
                        role = MoneyRole.Balance,
                    )
                }
                LookAheadSection(state, languageTag, onEvent)
            }
        }
    }
}

/**
 * "Look until": the same figures as the hero card but up to a chosen day (`group_outlook(p_until)`), for example the
 * next pay day or a date past the end of the period. Every figure is the database's.
 */
@Composable
private fun LookAheadSection(state: GroupProjectionUiState, languageTag: String, onEvent: (GroupProjectionEvent) -> Unit) {
    FormSection(title = stringResource(Res.string.group_look_ahead_title)) {
        DateFormTile(
            label = stringResource(Res.string.outlook_until_label),
            date = state.lookAheadDay,
            onDateSelected = { onEvent(GroupProjectionEvent.LookAheadSelected(it)) },
            emptyText = stringResource(Res.string.balance_on_day_choose),
            onClear = if (state.lookAheadDay != null) ({ onEvent(GroupProjectionEvent.LookAheadCleared) }) else null,
            note = if (state.lookAheadDay == null) stringResource(Res.string.group_look_ahead_note) else null,
        )
        val figures = state.lookAhead
        val day = state.lookAheadDay
        if (figures != null && day != null) {
            StatCard(
                currencyCode = state.currencyCode,
                rows = buildList {
                    add(StatRow(stringResource(Res.string.group_summary_free_today), figures.freeTodayCents, MoneyRole.Balance))
                    if (figures.committedShortfallCents > 0) {
                        add(StatRow(stringResource(Res.string.group_hero_note_commitments), -figures.committedShortfallCents, MoneyRole.Flow))
                    }
                    if (figures.pendingOutCents > 0) {
                        add(StatRow(stringResource(Res.string.group_hero_note_contributions), -figures.pendingOutCents, MoneyRole.Flow))
                    }
                    if (figures.pendingTargetsCents > 0) {
                        add(StatRow(stringResource(Res.string.group_look_ahead_targets), -figures.pendingTargetsCents, MoneyRole.Flow))
                    }
                    if (figures.pendingIncomeCents > 0) {
                        add(StatRow(stringResource(Res.string.group_hero_note_income), figures.pendingIncomeCents, MoneyRole.Flow))
                    }
                    add(
                        StatRow(
                            stringResource(Res.string.group_look_ahead_free_on, formatDate(day, languageTag)),
                            figures.freeProjectedCents,
                            MoneyRole.Balance,
                            emphasised = true,
                        ),
                    )
                },
            )
        }
    }
}


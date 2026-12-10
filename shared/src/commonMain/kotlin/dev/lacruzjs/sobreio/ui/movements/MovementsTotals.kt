package dev.lacruzjs.sobreio.ui.movements

import dev.lacruzjs.sobreio.ui.components.displayName
import dev.lacruzjs.sobreio.generated.resources.envelope_transfer_unknown_envelope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.lacruzjs.sobreio.domain.model.Envelope
import dev.lacruzjs.sobreio.domain.model.MovementReport
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.chart_flows_description
import dev.lacruzjs.sobreio.generated.resources.chart_flows_period
import dev.lacruzjs.sobreio.generated.resources.chart_legend_in
import dev.lacruzjs.sobreio.generated.resources.chart_legend_out
import dev.lacruzjs.sobreio.generated.resources.movements_report_by_envelope
import dev.lacruzjs.sobreio.generated.resources.movements_report_by_period
import dev.lacruzjs.sobreio.generated.resources.movements_report_loading
import dev.lacruzjs.sobreio.generated.resources.movements_report_open
import dev.lacruzjs.sobreio.generated.resources.movements_report_title
import dev.lacruzjs.sobreio.generated.resources.movements_totals_all_dates
import dev.lacruzjs.sobreio.generated.resources.movements_totals_footer
import dev.lacruzjs.sobreio.generated.resources.movements_totals_net_period
import dev.lacruzjs.sobreio.generated.resources.filter_date_range
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import dev.lacruzjs.sobreio.ui.components.HeroCard
import dev.lacruzjs.sobreio.ui.components.HeroFigure
import dev.lacruzjs.sobreio.ui.components.HeroLabel
import dev.lacruzjs.sobreio.ui.format.formatDayMonth
import dev.lacruzjs.sobreio.generated.resources.movements_totals_net
import dev.lacruzjs.sobreio.ui.components.SoftTile
import dev.lacruzjs.sobreio.ui.components.FormSection
import dev.lacruzjs.sobreio.ui.components.MoneyText
import dev.lacruzjs.sobreio.ui.components.charts.ChartTable
import dev.lacruzjs.sobreio.ui.components.charts.ChartTableRow
import dev.lacruzjs.sobreio.ui.components.charts.ColumnGroup
import dev.lacruzjs.sobreio.ui.components.charts.ColumnSeries
import dev.lacruzjs.sobreio.ui.components.charts.GroupedColumnChart
import dev.lacruzjs.sobreio.ui.components.charts.ZoomableChart
import dev.lacruzjs.sobreio.ui.components.charts.ZoomedChartHeight
import dev.lacruzjs.sobreio.ui.components.charts.compactAmount
import dev.lacruzjs.sobreio.ui.components.charts.rememberChartZoom
import dev.lacruzjs.sobreio.ui.format.formatMoney
import dev.lacruzjs.sobreio.ui.format.formatMonthShort
import dev.lacruzjs.sobreio.ui.theme.LocalMoneyColors
import dev.lacruzjs.sobreio.ui.theme.MoneyRole
import org.jetbrains.compose.resources.stringResource

/*
 * Totals and report of what the Movements filters pick (D-54). Every figure is the database's
 * (`search_movements_summary`, `_by_period`, `_by_envelope`); the app only draws them. The card grows into the report page
 * with the chart zoom.
 */

private const val ZOOM_REPORT = "movements-report"

/**
 * The hero card of the Movements list: "Net of the period" (the total of what the filters pick) with the date filter in
 * force at the right, and one footer line with what came in and went out. A tap opens the report page: [onOpenReport] is
 * the Movements tab's route to it; the level 3 lists of an account, an envelope or a tag (which sit in an extra pane, where
 * no other pane may open) pass null and zoom the report over the list.
 */
@Composable
internal fun TotalsCard(state: MovementsUiState, onEvent: (MovementsEvent) -> Unit, onOpenReport: (() -> Unit)?) {
    val totals = state.totals ?: return
    val languageTag = Locale.current.toLanguageTag()
    val zoomReport = rememberChartZoom(ZOOM_REPORT, stringResource(Res.string.movements_report_title)) {
        ReportPage(state.report, state.currencyCode, state::envelope)
    }
    val openReport = onOpenReport ?: zoomReport
    val period = state.datePreset == DatePreset.ThisPeriod || state.datePreset == DatePreset.PreviousPeriod
    val datesText = when {
        state.datePreset != null && state.datePreset != DatePreset.Custom -> stringResource(state.datePreset.labelRes())
        state.filter.from != null && state.filter.to != null -> stringResource(
            Res.string.filter_date_range,
            formatDayMonth(state.filter.from, languageTag),
            formatDayMonth(state.filter.to, languageTag),
        )
        else -> stringResource(Res.string.movements_totals_all_dates)
    }
    ZoomableChart(ZOOM_REPORT, Modifier.padding(bottom = 8.dp)) {
        HeroCard(
            modifier = Modifier
                .clip(MaterialTheme.shapes.large)
                .clickable(
                    onClickLabel = stringResource(Res.string.movements_report_open),
                    role = Role.Button,
                    onClick = {
                        // Only the zoom needs the tab to read the report: the page reads its own
                        if (onOpenReport == null) onEvent(MovementsEvent.ReportOpened)
                        openReport()
                    },
                ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HeroLabel(
                    text = stringResource(if (period) Res.string.movements_totals_net_period else Res.string.movements_totals_net),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                HeroLabel(text = datesText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            HeroFigure(amountCents = totals.netCents, currencyCode = state.currencyCode)
            HeroLabel(
                text = stringResource(
                    Res.string.movements_totals_footer,
                    formatMoney(totals.inflowCents, state.currencyCode, languageTag),
                    formatMoney(totals.outflowCents, state.currencyCode, languageTag),
                ),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The report: in and out per period (chart and table) and what each envelope took or received. */
@Composable
internal fun ReportPage(report: MovementReport?, currencyCode: String, envelope: (String?) -> Envelope?) {
    val languageTag = Locale.current.toLanguageTag()
    if (report == null) {
        Text(
            text = stringResource(Res.string.movements_report_loading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    if (report.periods.isNotEmpty()) {
        FormSection(title = stringResource(Res.string.movements_report_by_period)) {
            SoftTile {
                GroupedColumnChart(
                    series = listOf(
                        ColumnSeries(stringResource(Res.string.chart_legend_in), LocalMoneyColors.current.inflow),
                        ColumnSeries(stringResource(Res.string.chart_legend_out), LocalMoneyColors.current.outflow),
                    ),
                    groups = report.periods.map { ColumnGroup(formatMonthShort(it.start, languageTag), listOf(it.inflowCents, it.outflowCents)) },
                    formatY = { compactAmount(it, languageTag) },
                    formatValue = { formatMoney(it, currencyCode, languageTag) },
                    contentDescription = stringResource(
                        Res.string.chart_flows_description,
                        report.periods.size,
                        report.periods.map {
                            stringResource(
                                Res.string.chart_flows_period,
                                formatMonthShort(it.start, languageTag),
                                formatMoney(it.inflowCents, currencyCode, languageTag),
                                formatMoney(it.outflowCents, currencyCode, languageTag),
                            )
                        }.joinToString(" "),
                    ),
                    height = ZoomedChartHeight,
                )
            }
            ChartTable(
                columns = listOf(stringResource(Res.string.chart_legend_in), stringResource(Res.string.chart_legend_out)),
                rows = report.periods.asReversed().map {
                    ChartTableRow(formatMonthShort(it.start, languageTag), listOf(it.inflowCents, -it.outflowCents))
                },
                currencyCode = currencyCode,
                role = MoneyRole.Flow,
            )
        }
    }
    if (report.envelopes.isNotEmpty()) {
        val unknown = stringResource(Res.string.envelope_transfer_unknown_envelope)
        val biggest = report.envelopes.maxOf { maxOf(it.outflowCents, it.inflowCents) }.coerceAtLeast(1)
        FormSection(title = stringResource(Res.string.movements_report_by_envelope)) {
            SoftTile {
                report.envelopes.forEach { row ->
                    val envelope = envelope(row.envelopeId)
                    val name = envelope?.displayName() ?: unknown
                    val spent = row.outflowCents >= row.inflowCents
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            MoneyText(
                                amountCents = if (spent) -row.outflowCents else row.inflowCents,
                                currencyCode = currencyCode,
                                role = MoneyRole.Flow,
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                        // Bar length is a display ratio of two database figures, not a sum
                        val fraction = (if (spent) row.outflowCents else row.inflowCents).toFloat() / biggest
                        Box(
                            Modifier
                                .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                                .height(6.dp)
                                .background(
                                    if (spent) LocalMoneyColors.current.outflow else LocalMoneyColors.current.inflow,
                                    RoundedCornerShape(3.dp),
                                ),
                        )
                    }
                }
            }
        }
    }
}

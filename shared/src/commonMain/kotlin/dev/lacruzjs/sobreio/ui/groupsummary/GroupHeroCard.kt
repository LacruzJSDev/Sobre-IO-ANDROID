// The Group tab's hero card: really free today, its projection chart and the figure that explains it.

package dev.lacruzjs.sobreio.ui.groupsummary

import dev.lacruzjs.sobreio.ui.components.charts.ChartRangeChips
import androidx.compose.ui.draw.alpha
import dev.lacruzjs.sobreio.generated.resources.info_free_today_3
import dev.lacruzjs.sobreio.generated.resources.info_free_today_2
import dev.lacruzjs.sobreio.generated.resources.info_free_today_1
import dev.lacruzjs.sobreio.ui.components.HeroLabelWithInfo
import androidx.compose.ui.draw.clip
import dev.lacruzjs.sobreio.generated.resources.chart_table_free
import dev.lacruzjs.sobreio.ui.components.charts.DayLineChart
import dev.lacruzjs.sobreio.ui.components.charts.ChartTableRow
import dev.lacruzjs.sobreio.ui.components.charts.ChartTable
import dev.lacruzjs.sobreio.ui.components.charts.ZoomableChart
import dev.lacruzjs.sobreio.ui.components.charts.rememberChartZoom
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.lacruzjs.sobreio.domain.model.GroupOutlook
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.group_hero_chart_description
import dev.lacruzjs.sobreio.generated.resources.group_hero_drops
import dev.lacruzjs.sobreio.generated.resources.group_hero_free_end
import dev.lacruzjs.sobreio.generated.resources.group_hero_income_until
import dev.lacruzjs.sobreio.generated.resources.group_hero_open
import dev.lacruzjs.sobreio.generated.resources.group_hero_days_left
import dev.lacruzjs.sobreio.generated.resources.group_hero_last_day
import dev.lacruzjs.sobreio.ui.components.SoftTile
import dev.lacruzjs.sobreio.ui.components.HeroCard
import dev.lacruzjs.sobreio.ui.components.HeroFigure
import dev.lacruzjs.sobreio.ui.components.HeroLabel
import dev.lacruzjs.sobreio.ui.components.charts.LineChartPoint
import dev.lacruzjs.sobreio.ui.format.formatDate
import dev.lacruzjs.sobreio.ui.format.formatDayMonth
import dev.lacruzjs.sobreio.ui.format.formatMoney
import dev.lacruzjs.sobreio.ui.theme.LocalHeroColors
import dev.lacruzjs.sobreio.ui.theme.MoneyRole
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The hero card: the free money at the end of the period (D1, `free_projected`) with the days left, and one footer line
 * with the income still to arrive up to that day (or, with none, the lowest day when the money goes below zero). No chart
 * inside: the whole card opens the zoomed page (the projection chart, its table and "Look ahead"). The big figure is
 * always white; when it is negative a "Below zero" chip says so (`HeroFigure`).
 */
@Composable
internal fun GroupHero(state: GroupSummaryUiState, outlook: GroupOutlook, languageTag: String, onEvent: (GroupSummaryEvent) -> Unit) {
    val hero = LocalHeroColors.current
    val today = state.today
    val title = stringResource(Res.string.group_hero_free_end)
    HeroCard(
        modifier = Modifier
            .clip(MaterialTheme.shapes.large)
            .clickable(
                onClickLabel = stringResource(Res.string.group_hero_open),
                role = Role.Button,
                onClick = { onEvent(GroupSummaryEvent.ProjectionClicked) },
            ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeroLabelWithInfo(
                text = title,
                infoTitle = title,
                paragraphs = listOf(Res.string.info_free_today_1, Res.string.info_free_today_2, Res.string.info_free_today_3),
                helpAnchor = "libre-de-verdad",
                modifier = Modifier.weight(1f),
            )
            state.daysLeft?.let { left ->
                HeroLabel(
                    text = if (left == 0) {
                        stringResource(Res.string.group_hero_last_day)
                    } else {
                        pluralStringResource(Res.plurals.group_hero_days_left, left, left)
                    },
                )
            }
        }
        HeroFigure(amountCents = outlook.freeProjectedCents, currencyCode = state.currencyCode)
        val lowest = state.lowestPoint
        when {
            outlook.pendingIncomeCents > 0 -> HeroLabel(
                text = stringResource(
                    Res.string.group_hero_income_until,
                    formatMoney(outlook.pendingIncomeCents, state.currencyCode, languageTag),
                    formatDayMonth(outlook.periodEnd, languageTag),
                ),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            lowest != null -> Text(
                text = stringResource(
                    Res.string.group_hero_drops,
                    formatMoney(lowest.freeCents, state.currencyCode, languageTag),
                    formatDayMonth(lowest.day, languageTag),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = hero.negativeOnContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            else -> Spacer(Modifier.height(0.dp))
        }
    }
}

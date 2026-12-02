package dev.lacruzjs.sobreio.ui.components.charts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.lacruzjs.sobreio.domain.model.AheadRange
import dev.lacruzjs.sobreio.domain.model.PastRange
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.chart_range_ahead
import dev.lacruzjs.sobreio.generated.resources.chart_range_back
import dev.lacruzjs.sobreio.generated.resources.range_1m
import dev.lacruzjs.sobreio.generated.resources.range_1y
import dev.lacruzjs.sobreio.generated.resources.range_3m
import dev.lacruzjs.sobreio.generated.resources.range_6m
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The range of a zoomed chart (D-59): a row of chips for how far back it looks ([past], left out when null: a projection
 * has no past) and one for how far ahead ([ahead], left out when null). Each row has a muted caption.
 */
@Composable
fun ChartRangeChips(
    past: PastRange?,
    onPastSelected: (PastRange) -> Unit,
    ahead: AheadRange?,
    onAheadSelected: (AheadRange) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (past != null) {
            ChipRow(Res.string.chart_range_back, PastRange.entries, past, { it.labelRes() }, onPastSelected)
        }
        if (ahead != null) {
            ChipRow(Res.string.chart_range_ahead, AheadRange.entries, ahead, { it.labelRes() }, onAheadSelected)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipRow(caption: StringResource, options: List<T>, selected: T, label: (T) -> StringResource, onSelected: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(caption),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelected(option) },
                    label = { Text(stringResource(label(option))) },
                    shape = MaterialTheme.shapes.medium,
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    border = null,
                )
            }
        }
    }
}

private fun PastRange.labelRes() = when (this) {
    PastRange.OneMonth -> Res.string.range_1m
    PastRange.ThreeMonths -> Res.string.range_3m
    PastRange.SixMonths -> Res.string.range_6m
    PastRange.OneYear -> Res.string.range_1y
}

private fun AheadRange.labelRes() = when (this) {
    AheadRange.ThreePeriods -> Res.string.range_3m
    AheadRange.SixPeriods -> Res.string.range_6m
    AheadRange.OneYear -> Res.string.range_1y
}

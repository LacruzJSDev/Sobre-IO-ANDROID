// The Group tab's sections: the next movements, where the money went and in and out by period.

package dev.lacruzjs.sobreio.ui.groupsummary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.lacruzjs.sobreio.domain.model.DueOccurrence
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.group_next_empty
import dev.lacruzjs.sobreio.generated.resources.group_next_open
import dev.lacruzjs.sobreio.generated.resources.group_next_open_pending
import dev.lacruzjs.sobreio.generated.resources.group_next_title
import dev.lacruzjs.sobreio.generated.resources.ic_list
import dev.lacruzjs.sobreio.domain.model.NEXT_DUE_WINDOW_DAYS
import dev.lacruzjs.sobreio.ui.commitments.icon
import dev.lacruzjs.sobreio.ui.components.EntityAvatar
import dev.lacruzjs.sobreio.ui.components.IconActionButton
import org.jetbrains.compose.resources.vectorResource
import dev.lacruzjs.sobreio.ui.components.SoftTile
import dev.lacruzjs.sobreio.ui.components.FormSection
import dev.lacruzjs.sobreio.ui.components.MoneyText
import dev.lacruzjs.sobreio.ui.format.formatWeekdayDayMonth
import dev.lacruzjs.sobreio.ui.theme.MoneyRole
import org.jetbrains.compose.resources.stringResource

/**
 * "Next movements": the first due dates from tomorrow on, read only, soonest first. The icon at the right of the title opens
 * the review screen, where the ones already due are confirmed or skipped and the next ones can be registered before they are
 * due; its badge counts the ones waiting for review.
 */
@Composable
internal fun NextMovementsSection(state: GroupSummaryUiState, languageTag: String, onEvent: (GroupSummaryEvent) -> Unit) {
    val reviewLabel = if (state.pendingCount > 0) {
        stringResource(Res.string.group_next_open_pending, state.pendingCount)
    } else {
        stringResource(Res.string.group_next_open)
    }
    FormSection(
        title = stringResource(Res.string.group_next_title, NEXT_DUE_WINDOW_DAYS),
        action = {
            IconActionButton(
                icon = vectorResource(Res.drawable.ic_list),
                iconSize = 24.dp,
                label = reviewLabel,
                badge = state.pendingCount,
                onClick = { onEvent(GroupSummaryEvent.ReviewClicked) },
            )
        },
    ) {
        SoftTile {
            if (state.upcoming.isEmpty()) {
                Text(
                    text = stringResource(Res.string.group_next_empty, NEXT_DUE_WINDOW_DAYS),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                state.upcoming.forEach { item -> NextMovementRow(item, state.currencyCode, languageTag) }
            }
        }
    }
}

@Composable
private fun NextMovementRow(item: DueOccurrence, currencyCode: String, languageTag: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // No entity colour: a commitment is drawn in ink with the icon of its kind, as in the review screen
        EntityAvatar(name = item.name, icon = item.kind.icon(), color = null, size = 32.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = formatWeekdayDayMonth(item.dueDate, languageTag),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        MoneyText(
            amountCents = item.signedCents,
            currencyCode = currencyCode,
            role = MoneyRole.Flow,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

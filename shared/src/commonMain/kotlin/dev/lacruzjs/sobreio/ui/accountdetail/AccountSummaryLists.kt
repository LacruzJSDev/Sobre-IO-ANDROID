// Account detail Summary: "Until end of period" and the latest movements.

package dev.lacruzjs.sobreio.ui.accountdetail

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.clickable
import dev.lacruzjs.sobreio.ui.components.SoftTile
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.lacruzjs.sobreio.domain.model.MovementKind
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.action_see_all_movements
import dev.lacruzjs.sobreio.generated.resources.ic_list
import dev.lacruzjs.sobreio.generated.resources.detail_no_movements
import dev.lacruzjs.sobreio.generated.resources.detail_section_latest
import dev.lacruzjs.sobreio.generated.resources.detail_section_until_end
import dev.lacruzjs.sobreio.generated.resources.forecast_projected_end
import dev.lacruzjs.sobreio.generated.resources.forecast_shortfall
import dev.lacruzjs.sobreio.generated.resources.envelopes_unassigned
import dev.lacruzjs.sobreio.generated.resources.movement_from_account
import dev.lacruzjs.sobreio.generated.resources.movement_to_account
import dev.lacruzjs.sobreio.ui.accounts.labelRes
import dev.lacruzjs.sobreio.ui.components.EntityAvatar
import dev.lacruzjs.sobreio.ui.components.FormSection
import dev.lacruzjs.sobreio.ui.components.StatCard
import dev.lacruzjs.sobreio.ui.components.StatRow
import dev.lacruzjs.sobreio.ui.format.formatMoney
import dev.lacruzjs.sobreio.ui.format.formatDate
import dev.lacruzjs.sobreio.ui.format.formatDayMonth
import dev.lacruzjs.sobreio.ui.theme.MoneyRole
import dev.lacruzjs.sobreio.ui.components.MoneyText
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import dev.lacruzjs.sobreio.ui.components.IconActionButton

/**
 * "Until end of period": what is due before the period closes (the upcoming rows) and, last and emphasised, the balance
 * the account is projected to end with, with the shortfall warning when it dips below zero on the way. Both come from the
 * database (`upcoming_occurrences`, `account_forecast`); nothing is summed here. Left out when it has neither.
 */
@Composable
internal fun UntilEndOfPeriodSection(state: AccountDetailUiState, languageTag: String) {
    val forecast = state.forecast
    if (state.upcoming.isEmpty() && forecast == null) return
    FormSection(title = stringResource(Res.string.detail_section_until_end)) {
        if (state.upcoming.isNotEmpty()) {
            SoftTile {
                state.upcoming.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = formatDate(item.dueDate, languageTag),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        MoneyText(
                            amountCents = item.amountCents,
                            currencyCode = state.currencyCode,
                            role = MoneyRole.Flow,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        if (forecast != null) {
            val date = state.shortfallDate ?: state.periodEnd ?: state.today
            StatCard(
                currencyCode = state.currencyCode,
                rows = listOf(StatRow(stringResource(Res.string.forecast_projected_end), forecast.projectedEndCents, MoneyRole.Balance, emphasised = true)),
                warning = if (forecast.shortfallCents > 0) {
                    stringResource(
                        Res.string.forecast_shortfall,
                        formatMoney(forecast.shortfallCents, state.currencyCode, languageTag),
                        date?.let { formatDayMonth(it, languageTag) }.orEmpty(),
                    )
                } else {
                    null
                },
            )
        }
    }
}

@Composable
internal fun LatestMovementsSection(state: AccountDetailUiState, languageTag: String, onEvent: (AccountDetailEvent) -> Unit) {
    FormSection(
        title = stringResource(Res.string.detail_section_latest),
        action = {
            IconActionButton(
                icon = vectorResource(Res.drawable.ic_list),
                iconSize = 24.dp,
                label = stringResource(Res.string.action_see_all_movements),
                onClick = { onEvent(AccountDetailEvent.SeeAllClicked) },
            )
        },
    ) {
        SoftTile {
            if (state.movements.isEmpty()) {
                Text(
                    text = stringResource(Res.string.detail_no_movements),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                state.movements.forEach { row ->
                    MovementRow(row, state.currencyCode, languageTag, onClick = { onEvent(AccountDetailEvent.MovementClicked(row.movement)) })
                }
            }
        }
    }
}

@Composable
private fun MovementRow(row: MovementRowState, currencyCode: String, languageTag: String, onClick: () -> Unit) {
    val movement = row.movement
    val primary = movement.notes ?: stringResource(movement.kind.labelRes())
    val secondary = when {
        row.counterAccountName != null && movement.kind == MovementKind.TransferOut ->
            stringResource(Res.string.movement_to_account, row.counterAccountName)
        row.counterAccountName != null && movement.kind == MovementKind.TransferIn ->
            stringResource(Res.string.movement_from_account, row.counterAccountName)
        row.envelopeIsUnassigned -> stringResource(Res.string.envelopes_unassigned)
        else -> row.envelopeName
    }
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EntityAvatar(name = row.authorName.orEmpty(), icon = null, color = null, size = 32.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = primary, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (secondary != null) {
                Text(
                    text = secondary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            MoneyText(
                amountCents = movement.amountCents,
                currencyCode = currencyCode,
                role = MoneyRole.Flow,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
            )
            Text(
                text = formatDayMonth(movement.date, languageTag),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

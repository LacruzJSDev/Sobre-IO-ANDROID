// Envelope detail: the read-only lists (bill payments, commitments that fund it, moves between envelopes, latest movements).

package dev.lacruzjs.sobreio.ui.envelopedetail

import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.lacruzjs.sobreio.domain.model.BillPayment
import dev.lacruzjs.sobreio.domain.model.Movement
import dev.lacruzjs.sobreio.domain.model.PaymentState
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.action_manage_transfers
import dev.lacruzjs.sobreio.generated.resources.action_see_all_movements
import dev.lacruzjs.sobreio.generated.resources.detail_no_movements
import dev.lacruzjs.sobreio.generated.resources.detail_section_latest
import dev.lacruzjs.sobreio.generated.resources.envelope_detail_section_commitments
import dev.lacruzjs.sobreio.generated.resources.envelope_detail_section_transfers
import dev.lacruzjs.sobreio.generated.resources.envelope_detail_transfers_empty
import dev.lacruzjs.sobreio.generated.resources.envelope_funding_row
import dev.lacruzjs.sobreio.generated.resources.envelope_detail_section_payments
import dev.lacruzjs.sobreio.generated.resources.envelope_payment_later
import dev.lacruzjs.sobreio.generated.resources.envelope_payment_overdue
import dev.lacruzjs.sobreio.generated.resources.envelope_payment_paid
import dev.lacruzjs.sobreio.generated.resources.envelope_payment_reserved
import dev.lacruzjs.sobreio.generated.resources.envelopes_unassigned
import dev.lacruzjs.sobreio.generated.resources.ic_list
import dev.lacruzjs.sobreio.generated.resources.row_subtitle
import dev.lacruzjs.sobreio.generated.resources.transfer_from
import dev.lacruzjs.sobreio.generated.resources.transfer_to
import dev.lacruzjs.sobreio.ui.components.SoftTile
import dev.lacruzjs.sobreio.ui.accountdetail.labelRes
import dev.lacruzjs.sobreio.ui.commitments.icon
import dev.lacruzjs.sobreio.ui.components.EntityAvatar
import dev.lacruzjs.sobreio.ui.components.FormSection
import dev.lacruzjs.sobreio.ui.components.IconActionButton
import dev.lacruzjs.sobreio.ui.components.MoneyText
import dev.lacruzjs.sobreio.ui.envelopes.labelRes
import dev.lacruzjs.sobreio.ui.envelopetransfers.originLabel
import dev.lacruzjs.sobreio.ui.format.formatDate
import dev.lacruzjs.sobreio.ui.format.formatDayMonth
import dev.lacruzjs.sobreio.ui.format.formatMoney
import dev.lacruzjs.sobreio.ui.format.formatMonthShort
import dev.lacruzjs.sobreio.ui.theme.LocalMoneyColors
import dev.lacruzjs.sobreio.ui.theme.MoneyRole
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/** The commitments that reserve money for the envelope, read only: tapping one opens its detail. */
@Composable
internal fun FundingSection(state: EnvelopeDetailUiState, languageTag: String, onEvent: (EnvelopeDetailEvent) -> Unit) {
    FormSection(title = stringResource(Res.string.envelope_detail_section_commitments), segmented = false) {
        state.funding.forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { onEvent(EnvelopeDetailEvent.CommitmentClicked(row.accountId, row.commitmentId)) }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EntityAvatar(name = row.name, icon = row.kind.icon(), color = null)
                Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
                    Text(text = row.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = stringResource(
                            Res.string.envelope_funding_row,
                            formatMoney(row.thisPeriodCents, state.currencyCode, languageTag),
                            formatDate(row.nextDueDate, languageTag),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Bills: the payments due this period as `envelope_progress.payments` lists them (D-61), each with its state in the colours
 * of the row's track: overdue orange, paid and reserved green, later neutral. A payment whose commitment (its `commitment_id`) reserves
 * money here now (`funding`) opens that commitment; one without an id opens nothing. Nothing is decided in the app: it only draws the answer.
 */
@Composable
internal fun PaymentsSection(
    state: EnvelopeDetailUiState,
    payments: List<BillPayment>,
    languageTag: String,
    onEvent: (EnvelopeDetailEvent) -> Unit,
) {
    val colors = LocalMoneyColors.current
    val month = formatMonthShort(state.today ?: payments.first().due, languageTag)
    FormSection(title = stringResource(Res.string.envelope_detail_section_payments, month), segmented = false) {
        payments.forEach { payment ->
            // By id, never by name: two commitments of one envelope may share a name
            val commitment = payment.commitmentId?.let { id -> state.funding.firstOrNull { it.commitmentId == id } }
            val (label, color, tone) = when (payment.state) {
                PaymentState.Overdue -> Triple(stringResource(Res.string.envelope_payment_overdue), colors.attention, colors.attention)
                PaymentState.Paid -> Triple(stringResource(Res.string.envelope_payment_paid), colors.inflow, MaterialTheme.colorScheme.onSurfaceVariant)
                PaymentState.Reserved -> Triple(stringResource(Res.string.envelope_payment_reserved), colors.inflow, MaterialTheme.colorScheme.onSurfaceVariant)
                PaymentState.Later -> Triple(
                    stringResource(Res.string.envelope_payment_later),
                    colors.inflow.copy(alpha = 0.35f),
                    MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (commitment != null) {
                            Modifier.clickable(role = Role.Button) {
                                onEvent(EnvelopeDetailEvent.CommitmentClicked(commitment.accountId, commitment.commitmentId))
                            }
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
                Column(modifier = Modifier.weight(1f).padding(start = 16.dp, end = 12.dp)) {
                    Text(text = payment.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = stringResource(Res.string.row_subtitle, formatDayMonth(payment.due, languageTag), label),
                        style = MaterialTheme.typography.bodySmall,
                        color = tone,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                MoneyText(
                    amountCents = payment.amountCents,
                    currencyCode = state.currencyCode,
                    role = MoneyRole.Plain,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * The newest moves between envelopes, read only. The icon on the right of the title opens the envelope's moves screen,
 * the only place where they are edited and deleted.
 */
@Composable
internal fun TransfersSection(state: EnvelopeDetailUiState, languageTag: String, onEvent: (EnvelopeDetailEvent) -> Unit) {
    FormSection(
        title = stringResource(Res.string.envelope_detail_section_transfers),
        action = {
            IconActionButton(
                icon = Icons.Filled.SwapHoriz,
                iconSize = 24.dp,
                label = stringResource(Res.string.action_manage_transfers),
                onClick = { onEvent(EnvelopeDetailEvent.TransfersClicked) },
            )
        },
    ) {
        SoftTile {
            if (state.transfers.isEmpty()) {
                Text(
                    text = stringResource(Res.string.envelope_detail_transfers_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                state.transfers.forEach { TransferItem(it, state.currencyCode, languageTag) }
            }
        }
    }
}

@Composable
private fun TransferItem(row: TransferRow, currencyCode: String, languageTag: String) {
    val label = row.transfer.originLabel()
    val other = if (row.otherIsUnassigned) stringResource(Res.string.envelopes_unassigned) else row.otherName
    val direction = other?.let {
        stringResource(if (row.signedCents > 0) Res.string.transfer_from else Res.string.transfer_to, it)
    }
    val date = formatDate(row.date, languageTag)
    val second = if (direction != null) stringResource(Res.string.row_subtitle, direction, date) else date
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = second,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        MoneyText(
            amountCents = row.signedCents,
            currencyCode = currencyCode,
            role = MoneyRole.Flow,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

@Composable
internal fun LatestMovementsSection(state: EnvelopeDetailUiState, languageTag: String, onEvent: (EnvelopeDetailEvent) -> Unit) {
    FormSection(
        title = stringResource(Res.string.detail_section_latest),
        action = {
            IconActionButton(
                icon = vectorResource(Res.drawable.ic_list),
                iconSize = 24.dp,
                label = stringResource(Res.string.action_see_all_movements),
                onClick = { onEvent(EnvelopeDetailEvent.SeeAllClicked) },
            )
        },
    ) {
        SoftTile {
            if (state.latestMovements.isEmpty()) {
                Text(
                    text = stringResource(Res.string.detail_no_movements),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                state.latestMovements.forEach { m ->
                    MovementItem(m, state, languageTag, onClick = { onEvent(EnvelopeDetailEvent.MovementClicked(m)) })
                }
            }
        }
    }
}

@Composable
private fun MovementItem(movement: Movement, state: EnvelopeDetailUiState, languageTag: String, onClick: () -> Unit) {
    val primary = movement.notes ?: stringResource(movement.kind.labelRes())
    val account = if (state.hasSeveralAccounts) state.accountNames[movement.accountId] else null
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = primary, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (account != null) {
                Text(
                    text = account,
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
                currencyCode = state.currencyCode,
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

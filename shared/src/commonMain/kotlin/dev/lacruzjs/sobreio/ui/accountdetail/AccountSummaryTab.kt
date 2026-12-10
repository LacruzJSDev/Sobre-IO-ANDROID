package dev.lacruzjs.sobreio.ui.accountdetail

import dev.lacruzjs.sobreio.ui.components.SoftTile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import dev.lacruzjs.sobreio.domain.model.Account
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.ui.format.formatShortDate
import dev.lacruzjs.sobreio.generated.resources.bank_import_action_import
import dev.lacruzjs.sobreio.generated.resources.bank_import_action_compare
import dev.lacruzjs.sobreio.generated.resources.bank_import_no_last_import
import dev.lacruzjs.sobreio.generated.resources.bank_import_last_import_value
import dev.lacruzjs.sobreio.generated.resources.bank_import_last_import
import dev.lacruzjs.sobreio.generated.resources.bank_import_section_bank
import dev.lacruzjs.sobreio.generated.resources.accounts_in_envelopes_title
import dev.lacruzjs.sobreio.generated.resources.accounts_outside_envelopes_title
import dev.lacruzjs.sobreio.generated.resources.detail_section_balance
import dev.lacruzjs.sobreio.generated.resources.holder_joint
import dev.lacruzjs.sobreio.generated.resources.row_subtitle
import dev.lacruzjs.sobreio.generated.resources.row_subtitle_three
import dev.lacruzjs.sobreio.ui.accounts.labelRes
import dev.lacruzjs.sobreio.ui.components.ErrorText
import dev.lacruzjs.sobreio.ui.components.SingleColumnLayout
import dev.lacruzjs.sobreio.ui.components.FormSection
import dev.lacruzjs.sobreio.ui.components.SecondaryButton
import dev.lacruzjs.sobreio.ui.theme.MoneyRole
import dev.lacruzjs.sobreio.ui.components.MoneyText
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Summary tab: balance, balance chart with its projection, one "Until end of period" section (next due items and the projected balance), latest movements and the comparison with the bank. One scrolling column of titled sections whose
 * content sits on soft tiles, with spacing and no dividers.
 */
@Composable
internal fun AccountSummaryTab(
    state: AccountDetailUiState,
    onEvent: (AccountDetailEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val account = state.account ?: return
    val languageTag = Locale.current.toLanguageTag()
    SingleColumnLayout(
        modifier = modifier,
        spacing = 12.dp,
        top = { ErrorText(state.actionError, modifier = Modifier.fillMaxWidth()) },
    ) {
        BalanceSection(account, state, languageTag)
        BalanceChartSection(state, languageTag, onEvent)
        UntilEndOfPeriodSection(state, languageTag)
        LatestMovementsSection(state, languageTag, onEvent)
        BankSection(state, languageTag, onEvent)
    }
}

/**
 * Everything about the bank in one place (D-52): when the account was last imported, and the two actions that check it
 * against the bank, compare the balance and import a statement.
 */
@Composable
private fun BankSection(state: AccountDetailUiState, languageTag: String, onEvent: (AccountDetailEvent) -> Unit) {
    FormSection(title = stringResource(Res.string.bank_import_section_bank)) {
        SoftTile {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.bank_import_last_import),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                val last = state.lastImport
                Text(
                    text = if (last?.createdDay != null) {
                        pluralStringResource(
                            Res.plurals.bank_import_last_import_value,
                            last.rowsTotal,
                            formatShortDate(last.createdDay, languageTag, state.today?.year ?: 0),
                            last.rowsTotal,
                        )
                    } else {
                        stringResource(Res.string.bank_import_no_last_import)
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            SecondaryButton(
                text = stringResource(Res.string.bank_import_action_compare),
                onClick = { onEvent(AccountDetailEvent.CompareClicked) },
                modifier = Modifier.weight(1f),
            )
            if (state.canImport) {
                SecondaryButton(
                    text = stringResource(Res.string.bank_import_action_import),
                    onClick = { onEvent(AccountDetailEvent.BankImportClicked) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BalanceSection(account: Account, state: AccountDetailUiState, languageTag: String) {
    FormSection(title = stringResource(Res.string.detail_section_balance), segmented = false) {
        MoneyText(
            amountCents = account.balanceCents,
            currencyCode = state.currencyCode,
            role = MoneyRole.Balance,
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        val kind = stringResource(account.kind.labelRes())
        val scope = stringResource(
            if (account.inEnvelopes) Res.string.accounts_in_envelopes_title else Res.string.accounts_outside_envelopes_title,
        )
        val subtitle = if (state.hasSeveralMembers) {
            stringResource(
                Res.string.row_subtitle_three,
                kind,
                state.holderName ?: stringResource(Res.string.holder_joint),
                scope,
            )
        } else {
            stringResource(Res.string.row_subtitle, kind, scope)
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

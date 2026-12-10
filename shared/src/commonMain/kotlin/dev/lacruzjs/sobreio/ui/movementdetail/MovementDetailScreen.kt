package dev.lacruzjs.sobreio.ui.movementdetail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.domain.model.Account
import dev.lacruzjs.sobreio.domain.model.Movement
import dev.lacruzjs.sobreio.domain.model.MovementOrigin
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.action_delete
import dev.lacruzjs.sobreio.generated.resources.action_retry
import dev.lacruzjs.sobreio.generated.resources.edit_movement_title
import dev.lacruzjs.sobreio.generated.resources.envelopes_unassigned
import dev.lacruzjs.sobreio.generated.resources.movement_detail_account
import dev.lacruzjs.sobreio.generated.resources.movement_detail_commitment
import dev.lacruzjs.sobreio.generated.resources.movement_detail_duplicate
import dev.lacruzjs.sobreio.generated.resources.movement_detail_envelope
import dev.lacruzjs.sobreio.generated.resources.movement_detail_from_account
import dev.lacruzjs.sobreio.generated.resources.movement_detail_import
import dev.lacruzjs.sobreio.generated.resources.movement_detail_import_named
import dev.lacruzjs.sobreio.generated.resources.movement_detail_more
import dev.lacruzjs.sobreio.generated.resources.movement_detail_note
import dev.lacruzjs.sobreio.generated.resources.movement_detail_registered_by
import dev.lacruzjs.sobreio.generated.resources.movement_detail_section_details
import dev.lacruzjs.sobreio.generated.resources.movement_detail_tags
import dev.lacruzjs.sobreio.generated.resources.movement_detail_title
import dev.lacruzjs.sobreio.generated.resources.movement_detail_to_account
import dev.lacruzjs.sobreio.generated.resources.movement_kind_transfer
import dev.lacruzjs.sobreio.generated.resources.movement_no_tags
import dev.lacruzjs.sobreio.generated.resources.row_subtitle
import dev.lacruzjs.sobreio.ui.accountdetail.labelRes
import dev.lacruzjs.sobreio.ui.components.ContentWidth
import dev.lacruzjs.sobreio.ui.components.DetailSkeleton
import dev.lacruzjs.sobreio.ui.components.EmptyState
import dev.lacruzjs.sobreio.ui.components.EntityAvatar
import dev.lacruzjs.sobreio.ui.components.FormInfoTile
import dev.lacruzjs.sobreio.ui.components.FormSection
import dev.lacruzjs.sobreio.ui.components.FormTile
import dev.lacruzjs.sobreio.ui.components.FormTileValue
import dev.lacruzjs.sobreio.ui.components.IconActionButton
import dev.lacruzjs.sobreio.ui.components.MoneyText
import dev.lacruzjs.sobreio.ui.components.ScreenHeader
import dev.lacruzjs.sobreio.ui.components.SingleColumnLayout
import dev.lacruzjs.sobreio.ui.components.contentMaxWidth
import dev.lacruzjs.sobreio.ui.components.displayName
import dev.lacruzjs.sobreio.ui.error.messageRes
import dev.lacruzjs.sobreio.ui.format.formatDate
import dev.lacruzjs.sobreio.ui.history.HistoryLine
import dev.lacruzjs.sobreio.ui.history.MovementHistorySection
import dev.lacruzjs.sobreio.ui.history.MovementHistoryViewModel
import dev.lacruzjs.sobreio.ui.components.IconCategory
import dev.lacruzjs.sobreio.ui.components.iconFor
import dev.lacruzjs.sobreio.ui.realtime.RefreshOnRemoteChange
import dev.lacruzjs.sobreio.ui.theme.EntityColor
import dev.lacruzjs.sobreio.ui.theme.MoneyRole
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import kotlin.math.abs

/**
 * Level 2 of the Movements tab (a detail pane; over the lists of an account, an envelope or a tag, an extra pane). Holds
 * the lambdas of the back stack. It reads again each time it is shown, so coming back from the form shows the edit.
 */
@Composable
fun MovementDetailRoute(
    groupId: String,
    movementId: String,
    source: String,
    onBack: () -> Unit,
    onEdit: (Movement) -> Unit,
    onDuplicate: (Movement) -> Unit,
    onOpenAccount: (accountId: String) -> Unit,
    onOpenEnvelope: (envelopeId: String) -> Unit,
    onOpenOrigin: (origin: MovementOrigin, accountId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MovementDetailViewModel = koinViewModel(key = "movement-$movementId") { parametersOf(groupId, movementId, source) },
    history: MovementHistoryViewModel = koinViewModel(key = "history-$movementId") { parametersOf(groupId, movementId, source) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val historyLines by history.lines.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        viewModel.onEvent(MovementDetailEvent.Refresh)
        history.refresh()
    }
    // Changes made elsewhere in the group are read as they happen (D-55)
    RefreshOnRemoteChange(paused = false) {
        viewModel.onEvent(MovementDetailEvent.Refresh)
        history.refresh()
    }
    MovementDetailScreen(
        state = state,
        historyLines = historyLines,
        onEvent = { event ->
            val movement = state.movement
            when (event) {
                MovementDetailEvent.BackClicked -> onBack()
                MovementDetailEvent.EditClicked -> movement?.let(onEdit)
                MovementDetailEvent.DuplicateClicked -> movement?.let(onDuplicate)
                MovementDetailEvent.AccountClicked -> movement?.let { onOpenAccount(it.accountId) }
                MovementDetailEvent.CounterAccountClicked -> movement?.counterAccountId?.let(onOpenAccount)
                MovementDetailEvent.EnvelopeClicked -> movement?.envelopeId?.let(onOpenEnvelope)
                MovementDetailEvent.OriginClicked -> {
                    val origin = state.origin
                    if (movement != null && origin != null) onOpenOrigin(origin, movement.accountId)
                }
                MovementDetailEvent.DeleteClicked -> {
                    // The list below hides the row and shows the Undo; this screen is gone at once
                    viewModel.onEvent(event)
                    onBack()
                }
                else -> viewModel.onEvent(event)
            }
        },
        modifier = modifier,
    )
}

@Composable
fun MovementDetailScreen(
    state: MovementDetailUiState,
    historyLines: List<HistoryLine>,
    onEvent: (MovementDetailEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val movement = state.movement
    Surface(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().contentMaxWidth(ContentWidth.List)) {
            ScreenHeader(
                isRefreshing = state.isRefreshing,
                title = stringResource(Res.string.movement_detail_title),
                onBack = { onEvent(MovementDetailEvent.BackClicked) },
                actions = {
                    if (movement != null && state.canEdit) {
                        IconActionButton(
                            icon = Icons.Filled.Edit,
                            label = stringResource(Res.string.edit_movement_title),
                            onClick = { onEvent(MovementDetailEvent.EditClicked) },
                        )
                    }
                    if (movement != null && (state.canDuplicate || state.canDelete)) OverflowMenu(state, onEvent)
                },
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            ) {
                when {
                    state.isLoading -> DetailSkeleton()
                    state.error != null || movement == null -> EmptyState(
                        message = stringResource((state.error ?: AppError.NotFound).messageRes()),
                    ) {
                        TextButton(onClick = { onEvent(MovementDetailEvent.Retry) }) {
                            Text(stringResource(Res.string.action_retry))
                        }
                    }
                    else -> DetailContent(state, movement, historyLines, onEvent)
                }
            }
        }
    }
}

/** ⋯ : Duplicate and Delete. */
@Composable
private fun OverflowMenu(state: MovementDetailUiState, onEvent: (MovementDetailEvent) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconActionButton(
            icon = Icons.Filled.MoreVert,
            label = stringResource(Res.string.movement_detail_more),
            onClick = { open = true },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (state.canDuplicate) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.movement_detail_duplicate)) },
                    leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                    onClick = {
                        open = false
                        onEvent(MovementDetailEvent.DuplicateClicked)
                    },
                )
            }
            if (state.canDelete) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.action_delete), color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    },
                    onClick = {
                        open = false
                        onEvent(MovementDetailEvent.DeleteClicked)
                    },
                )
            }
        }
    }
}

@Composable
private fun DetailContent(
    state: MovementDetailUiState,
    movement: Movement,
    historyLines: List<HistoryLine>,
    onEvent: (MovementDetailEvent) -> Unit,
) {
    val languageTag = Locale.current.toLanguageTag()
    SingleColumnLayout {
        // The figure, then its kind and date: nothing else repeats in the sections below
        Column(modifier = Modifier.padding(horizontal = 4.dp)) {
            MoneyText(
                amountCents = if (state.isTransfer) abs(movement.amountCents) else movement.amountCents,
                currencyCode = state.currencyCode,
                role = if (state.isTransfer) MoneyRole.Transfer else MoneyRole.Flow,
                style = MaterialTheme.typography.displaySmall,
            )
            val kind = stringResource(if (state.isTransfer) Res.string.movement_kind_transfer else movement.kind.labelRes())
            Text(
                text = stringResource(Res.string.row_subtitle, kind, formatDate(movement.date, languageTag)),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        FormSection(title = stringResource(Res.string.movement_detail_section_details)) {
            val account = state.account
            if (account != null) {
                LinkTile(
                    label = stringResource(if (state.isTransfer) Res.string.movement_detail_from_account else Res.string.movement_detail_account),
                    value = account.name,
                    avatar = { AccountAvatar(account) },
                    onClick = { onEvent(MovementDetailEvent.AccountClicked) },
                )
            }
            state.counterAccount?.let { counter ->
                LinkTile(
                    label = stringResource(Res.string.movement_detail_to_account),
                    value = counter.name,
                    avatar = { AccountAvatar(counter) },
                    onClick = { onEvent(MovementDetailEvent.CounterAccountClicked) },
                )
            }
            if (!state.isTransfer && movement.envelopeId != null) {
                val envelope = state.envelope
                LinkTile(
                    label = stringResource(Res.string.movement_detail_envelope),
                    value = envelope?.displayName() ?: stringResource(Res.string.envelopes_unassigned),
                    avatar = envelope?.let { e ->
                        {
                            EntityAvatar(
                                name = e.name,
                                icon = iconFor(IconCategory.Envelope, e.icon),
                                color = EntityColor.fromHex(e.color),
                                size = 28.dp,
                            )
                        }
                    },
                    onClick = if (envelope != null) ({ onEvent(MovementDetailEvent.EnvelopeClicked) }) else null,
                )
            }
            if (!state.isTransfer && !movement.isGroupTransfer) {
                FormInfoTile(
                    title = stringResource(Res.string.movement_detail_tags),
                    text = state.tags.takeIf { it.isNotEmpty() }?.joinToString(", ") { it.name }
                        ?: stringResource(Res.string.movement_no_tags),
                )
            }
            movement.notes?.let { notes -> FormInfoTile(title = stringResource(Res.string.movement_detail_note), text = notes) }
            state.authorName?.let { name ->
                FormTile(label = stringResource(Res.string.movement_detail_registered_by)) { FormTileValue(name) }
            }
            when (val origin = state.origin) {
                is MovementOrigin.Commitment -> LinkTile(
                    label = stringResource(Res.string.movement_detail_commitment),
                    value = origin.name,
                    onClick = { onEvent(MovementDetailEvent.OriginClicked) },
                )
                is MovementOrigin.BankImport -> LinkTile(
                    label = stringResource(Res.string.movement_detail_import),
                    value = origin.fileName ?: stringResource(Res.string.movement_detail_import_named),
                    // The movements the import brought are the ones with its tag
                    onClick = if (origin.tagId != null) ({ onEvent(MovementDetailEvent.OriginClicked) }) else null,
                )
                null -> Unit
            }
        }

        // The change history lives here only, no longer at the end of the edit form
        MovementHistorySection(historyLines)
    }
}

@Composable
private fun AccountAvatar(account: Account) {
    EntityAvatar(
        name = account.name,
        icon = iconFor(IconCategory.Account, account.icon),
        color = EntityColor.fromHex(account.color),
        size = 28.dp,
    )
}

/** A data tile; with [onClick] it ends in › and opens the thing it names. */
@Composable
private fun LinkTile(
    label: String,
    value: String,
    onClick: (() -> Unit)?,
    avatar: (@Composable () -> Unit)? = null,
) {
    FormTile(label = label, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (avatar != null) {
                avatar()
                Spacer(Modifier.width(8.dp))
            }
            FormTileValue(value)
            if (onClick != null) {
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

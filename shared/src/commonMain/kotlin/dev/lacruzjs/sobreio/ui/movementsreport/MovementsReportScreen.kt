package dev.lacruzjs.sobreio.ui.movementsreport

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.lacruzjs.sobreio.domain.model.MovementFilter
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.action_retry
import dev.lacruzjs.sobreio.generated.resources.movements_report_title
import dev.lacruzjs.sobreio.ui.components.CardPage
import dev.lacruzjs.sobreio.ui.components.DetailSkeleton
import dev.lacruzjs.sobreio.ui.components.EmptyState
import dev.lacruzjs.sobreio.ui.error.messageRes
import dev.lacruzjs.sobreio.ui.movements.ReportPage
import dev.lacruzjs.sobreio.ui.realtime.RefreshOnRemoteChange
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The page the Movements tab's card opens ([dev.lacruzjs.sobreio.navigation.MovementsReport]): the report of the list's
 * [filter]. [onBack] is null when a tablet shows it by default beside the list.
 */
@Composable
fun MovementsReportRoute(
    groupId: String,
    filter: MovementFilter,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    viewModel: MovementsReportViewModel = koinViewModel { parametersOf(groupId, filter) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onEvent(MovementsReportEvent.Refresh) }
    RefreshOnRemoteChange { viewModel.onEvent(MovementsReportEvent.Refresh) }
    MovementsReportScreen(state = state, onEvent = viewModel::onEvent, onBack = onBack, modifier = modifier)
}

@Composable
fun MovementsReportScreen(
    state: MovementsReportUiState,
    onEvent: (MovementsReportEvent) -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    CardPage(
        title = stringResource(Res.string.movements_report_title),
        onBack = onBack,
        modifier = modifier,
        isRefreshing = state.isRefreshing,
    ) {
        when {
            state.isLoading -> DetailSkeleton()
            state.error != null -> EmptyState(message = stringResource(state.error.messageRes())) {
                TextButton(onClick = { onEvent(MovementsReportEvent.Refresh) }) { Text(stringResource(Res.string.action_retry)) }
            }
            else -> ReportPage(state.report, state.currencyCode, state::envelope)
        }
    }
}

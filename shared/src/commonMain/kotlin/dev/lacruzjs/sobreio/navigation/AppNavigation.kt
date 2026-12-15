package dev.lacruzjs.sobreio.navigation

import kotlin.math.abs
import dev.lacruzjs.sobreio.ui.movementdetail.MovementDetailRoute
import dev.lacruzjs.sobreio.domain.model.MovementSource
import dev.lacruzjs.sobreio.domain.model.MovementOrigin
import dev.lacruzjs.sobreio.domain.model.MovementKind
import dev.lacruzjs.sobreio.ui.movements.TagMovementsRoute
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirectiveWithTwoPanesOnMediumWidth
import androidx.window.core.layout.WindowSizeClass
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import dev.lacruzjs.sobreio.data.debug.RequestObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import dev.lacruzjs.sobreio.data.errors.ErrorReporter
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SinglePaneSceneStrategy
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.animation.AnimatedContentTransitionScope
import dev.lacruzjs.sobreio.data.local.LastGroupStore
import dev.lacruzjs.sobreio.ui.accountdetail.AccountDetailRoute
import dev.lacruzjs.sobreio.ui.accountstotal.AccountsTotalRoute
import dev.lacruzjs.sobreio.ui.components.DetailSkeleton
import dev.lacruzjs.sobreio.ui.group.GroupTabState
import dev.lacruzjs.sobreio.ui.groupprojection.GroupProjectionRoute
import dev.lacruzjs.sobreio.ui.movementsreport.MovementsReportRoute
import dev.lacruzjs.sobreio.ui.bankimport.BankImportRoute
import dev.lacruzjs.sobreio.ui.accountform.AccountFormRoute
import dev.lacruzjs.sobreio.ui.commitmentdetail.CommitmentDetailRoute
import dev.lacruzjs.sobreio.ui.commitmentform.CommitmentFormRoute
import dev.lacruzjs.sobreio.ui.envelopedetail.EnvelopeDetailRoute
import dev.lacruzjs.sobreio.ui.envelopeform.EnvelopeFormRoute
import dev.lacruzjs.sobreio.ui.envelopetransfers.EnvelopeTransferFormRoute
import dev.lacruzjs.sobreio.ui.envelopetransfers.EnvelopeTransfersRoute
import dev.lacruzjs.sobreio.ui.group.GroupRoute
import dev.lacruzjs.sobreio.ui.groupform.GroupFormRoute
import dev.lacruzjs.sobreio.ui.groupreview.GroupReviewRoute
import dev.lacruzjs.sobreio.ui.groups.GroupsRoute
import dev.lacruzjs.sobreio.ui.groupsettings.GroupSettingsRoute
import dev.lacruzjs.sobreio.ui.tags.TagsRoute
import dev.lacruzjs.sobreio.ui.movements.AccountMovementsRoute
import dev.lacruzjs.sobreio.ui.movements.EnvelopeMovementsRoute
import dev.lacruzjs.sobreio.domain.model.EntryKind
import dev.lacruzjs.sobreio.ui.movementform.MovementFormRoute
import dev.lacruzjs.sobreio.ui.movementform.MovementPrefill
import dev.lacruzjs.sobreio.ui.deleteaccount.DeleteAccountRoute
import dev.lacruzjs.sobreio.ui.profile.ProfileRoute
import dev.lacruzjs.sobreio.ui.timezone.TimeZonePickerRoute
import org.koin.compose.koinInject

/**
 * Screens shown while signed in. The stack starts with the user's last group alone (or Groups when there is none),
 * decided before the first frame from a synchronous read, so nothing flashes or animates at start-up. A group is a root and
 * so is Groups: the group's menu button replaces the stack with Groups, and picking a group replaces it with that group,
 * so back never moves between them.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun AppNavigation(userId: String, modifier: Modifier = Modifier) {
    val lastGroupStore: LastGroupStore = koinInject()
    // Only the first value matters: the saved back stack wins on later compositions and after recreation
    val initial = remember(userId) { initialBackStack(lastGroupStore.get(userId)) }
    val backStack = rememberNavBackStack(NavSavedStateConfiguration, *initial.toTypedArray())

    // Debug request log: the screen on top names the requests that follow (the group shell adds its tab). Reported while
    // composing, before the screen's ViewModel exists, so its first reads are already under its name.
    val requestObserver: RequestObserver = koinInject()
    val top = backStack.lastOrNull()
    remember(top) { if (top != null) requestObserver.screen(top::class.simpleName ?: "?") }
    // Error reports (D-62): the screen's name only, never its arguments; the group is checked by the database
    LaunchedEffect(top) { if (top != null) ErrorReporter.onScreen(top::class.simpleName ?: "?", (backStack.firstOrNull() as? Group)?.groupId) }

    // The time zone chosen in the picker, waiting for the group form below it to take it. Held here, above both
    // entries, because the form's ViewModel stays alive underneath the picker: the form applies it once and clears it.
    var pickedTimeZone by rememberSaveable { mutableStateOf<String?>(null) }

    // List-detail (AdaptiveListDetail): from a medium window (a tablet in portrait, an open foldable) the group (or Groups)
    // is the list pane and its detail screens open beside it; the directive keeps the panes off a vertical hinge. Beside a
    // detail the list takes 45 % of a medium window and a fixed width from expanded. Phones show one pane as before
    val adaptiveInfo = currentWindowAdaptiveInfoV2()
    // V2 adds the large and extra-large widths, which would allow a third pane from 1200 dp; the layout stays at two
    val directive = calculatePaneScaffoldDirectiveWithTwoPanesOnMediumWidth(adaptiveInfo)
        .let { it.copy(maxHorizontalPartitions = minOf(it.maxHorizontalPartitions, 2), horizontalPartitionSpacerSize = 0.dp) }
    val isExpanded = adaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
    val windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    // Expanded: the rail plus a list's width. Medium: 45 % of the window, never narrower than the rail plus a phone-sized list
    val listWidth = if (isExpanded) ListPaneWidth + GroupRailWidth else maxOf(windowWidth * 0.45f, GroupRailWidth + MinListPaneWidth)
    val listDetail = remember(directive, listWidth) { AdaptiveListDetail<NavKey>(directive = directive, listWidth = listWidth) }

    // The group's tab and what the page beside it needs; saved per group, so a new group starts on its first tab
    val groupId = (backStack.firstOrNull() as? Group)?.groupId
    val tabState = rememberSaveable(groupId, saver = GroupTabState.Saver) { GroupTabState() }
    val twoPanes = directive.maxHorizontalPartitions >= 2

    // A card's page: on a phone it opens over the tab; on a tablet the page beside the tab is already the one of the
    // selected tab's card, so tapping the card closes whatever detail covers it
    fun openCardPage(page: NavKey) {
        if (twoPanes) backStack.closeDetails() else backStack.add(page)
    }

    // The report open beside the Movements list follows the list's filters: when they change, it is replaced (never stacked)
    val shownFilter = tabState.movementsFilter
    LaunchedEffect(shownFilter, groupId) {
        val open = backStack.lastOrNull() as? MovementsReport
        if (shownFilter != null && groupId != null && open != null && open.groupId == groupId && open.filter != shownFilter) {
            backStack.openDetail(MovementsReport(groupId, shownFilter))
        }
    }

    // With two panes the group's right side is never empty: its tab's default page joins the stack that is shown (never the
    // saved one), so a detail replaces it and closing the detail brings it back
    val defaultDetail = if (twoPanes && groupId != null) {
        defaultDetail(groupId, tabState.tab, tabState.unassignedEnvelopeId, tabState.movementsFilter)
    } else {
        null
    }

    // A movement's detail: beside the Movements list it is the detail pane; over a list that is already an extra pane, or
    // over an account's or envelope's detail, it is the extra pane, so what it came from stays under it
    fun openMovementOver(groupId: String, movementId: String, source: MovementSource) {
        backStack.add(MovementDetailOver(groupId, movementId, source.name))
    }
    // An account or an envelope: replaces the detail beside the list on a tablet, a plain push on a phone (back returns)
    fun openRelated(page: NavKey) {
        if (twoPanes) backStack.openDetail(page) else backStack.add(page)
    }

    NavDisplay(
        backStack = backStack.withDefaultDetail(defaultDetail),
        modifier = modifier,
        onBack = { backStack.popToPrevious() },
        sceneStrategies = listOf(listDetail, SinglePaneSceneStrategy()),
        // Our own transitions, the same on every platform (see NavTransitions)
        transitionSpec = NavTransitions.push(),
        popTransitionSpec = NavTransitions.pop(),
        predictivePopTransitionSpec = NavTransitions.predictivePop(),
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
            // Screens know when they arrive and leave (focus on arrival, keyboard closed on leave)
            rememberEntryTransitionDecorator(),
        ),
        entryProvider = entryProvider {
            // Groups replaces the stack, so NavDisplay sees a forward move; it sits "behind" a group in the user's mind
            // (the menu button), so it arrives with the back animation instead
            // transitionSpec hands a Scene<*> scope; every scene of this NavDisplay is a Scene<NavKey>, so the cast holds
            @Suppress("UNCHECKED_CAST")
            val popTransition = NavDisplay.transitionSpec {
                NavTransitions.pop<NavKey>().invoke(this as AnimatedContentTransitionScope<Scene<NavKey>>)
            }
            entry<Groups>(metadata = listPane + popTransition) {
                GroupsRoute(
                    onOpenGroup = { groupId -> backStack.openGroup(groupId) },
                    onOpenProfile = { backStack.openDetail(Profile) },
                    onNewGroup = { backStack.add(GroupForm(null)) },
                )
            }
            entry<Group>(metadata = listPaneWithDefault) { key ->
                GroupRoute(
                    groupId = key.groupId,
                    onOpenGroups = { backStack.showOnlyGroups() },
                    onGroupGone = { backStack.showOnlyGroups() },
                    onCloseDetails = { backStack.closeDetails() },
                    onOpenSettings = { backStack.openDetail(GroupSettings(key.groupId)) },
                    onOpenReview = { backStack.openDetail(GroupReview(key.groupId)) },
                    onOpenProjection = { openCardPage(GroupProjection(key.groupId)) },
                    onOpenAccountsTotal = { openCardPage(AccountsTotal(key.groupId)) },
                    onOpenMovementsReport = { filter ->
                        openCardPage(MovementsReport(key.groupId, filter))
                    },
                    onOpenAccountForm = { accountId -> backStack.add(AccountForm(key.groupId, accountId)) },
                    onOpenAccount = { accountId -> backStack.openDetail(AccountDetail(key.groupId, accountId)) },
                    onOpenEnvelopeForm = { envelopeId -> backStack.add(EnvelopeForm(key.groupId, envelopeId)) },
                    onOpenEnvelope = { envelopeId -> backStack.openDetail(EnvelopeDetail(key.groupId, envelopeId)) },
                    onOpenUnassigned = { tabState.unassignedEnvelopeId?.let { openCardPage(EnvelopeDetail(key.groupId, it)) } },
                    onOpenEnvelopeTransferForm = { backStack.add(EnvelopeTransferForm(key.groupId, null)) },
                    onOpenMovementForm = { movementId, source ->
                        backStack.add(MovementForm(key.groupId, movementId, source?.name, null))
                    },
                    onOpenMovement = { movementId, source ->
                        backStack.openDetail(MovementDetail(key.groupId, movementId, source.name))
                    },
                    tabState = tabState,
                    onOpenTransferForm = { suggestion ->
                        backStack.add(
                            MovementForm(
                                groupId = key.groupId,
                                movementId = null,
                                source = null,
                                accountId = null,
                                prefillKind = EntryKind.Transfer.name,
                                prefillFromAccountId = suggestion.fromAccountId,
                                prefillToAccountId = suggestion.toAccountId,
                                prefillAmountCents = suggestion.amountCents,
                            ),
                        )
                    },
                )
            }
            entry<GroupReview>(metadata = detailPane) { key ->
                GroupReviewRoute(groupId = key.groupId, onBack = { backStack.popToPrevious() })
            }
            entry<GroupProjection>(metadata = detailPane) { key ->
                GroupProjectionRoute(groupId = key.groupId, onBack = { backStack.popToPrevious() })
            }
            entry<AccountsTotal>(metadata = detailPane) { key ->
                AccountsTotalRoute(groupId = key.groupId, onBack = { backStack.popToPrevious() })
            }
            entry<MovementsReport>(metadata = detailPane) { key ->
                MovementsReportRoute(groupId = key.groupId, filter = key.filter, onBack = { backStack.popToPrevious() })
            }
            // Not on the saved back stack: the page beside a tab with nothing open (see withDefaultDetail), so no back arrow
            entry<DefaultDetail>(metadata = defaultDetailPane) { key ->
                when (val page = key.page) {
                    is GroupProjection -> GroupProjectionRoute(groupId = page.groupId, onBack = null)
                    is AccountsTotal -> AccountsTotalRoute(groupId = page.groupId, onBack = null)
                    is MovementsReport -> MovementsReportRoute(groupId = page.groupId, filter = page.filter, onBack = null)
                    is EnvelopeDetail -> EnvelopeDetailRoute(
                        groupId = page.groupId,
                        envelopeId = page.envelopeId,
                        onBack = null,
                        onEdit = { backStack.add(EnvelopeForm(page.groupId, page.envelopeId)) },
                        onSeeAllMovements = { backStack.add(EnvelopeMovements(page.groupId, page.envelopeId)) },
                        onOpenTransfers = { backStack.add(EnvelopeTransfersOf(page.groupId, page.envelopeId)) },
                        onOpenMovement = { movementId, source -> openMovementOver(page.groupId, movementId, source) },
                        onOpenCommitment = { accountId, commitmentId ->
                            backStack.add(CommitmentDetail(page.groupId, accountId, commitmentId))
                        },
                    )
                    else -> DetailSkeleton()
                }
            }
            entry<AccountDetail>(metadata = detailPane) { key ->
                AccountDetailRoute(
                    groupId = key.groupId,
                    accountId = key.accountId,
                    onBack = { backStack.popToPrevious() },
                    onEdit = { backStack.add(AccountForm(key.groupId, key.accountId)) },
                    onOpenCommitmentForm = { commitmentId ->
                        backStack.add(CommitmentForm(key.groupId, key.accountId, commitmentId))
                    },
                    onOpenCommitment = { commitmentId ->
                        backStack.add(CommitmentDetail(key.groupId, key.accountId, commitmentId))
                    },
                    onSeeAllMovements = { backStack.add(AccountMovements(key.groupId, key.accountId)) },
                    onOpenMovement = { movementId, source -> openMovementOver(key.groupId, movementId, source) },
                    onImport = { backStack.add(BankImport(key.groupId, key.accountId)) },
                )
            }
            // Full screen, no pane: on a tablet it covers the list and the detail, like the forms
            entry<BankImport> { key ->
                BankImportRoute(
                    groupId = key.groupId,
                    accountId = key.accountId,
                    onClose = { backStack.popToPrevious() },
                    onOpenMovements = { tagId ->
                        backStack.popToPrevious()
                        backStack.add(AccountMovements(key.groupId, key.accountId, tagId))
                    },
                )
            }
            entry<AccountMovements>(metadata = extraPane) { key ->
                AccountMovementsRoute(
                    groupId = key.groupId,
                    accountId = key.accountId,
                    tagId = key.tagId,
                    onBack = { backStack.popToPrevious() },
                    onOpenMovementForm = { movementId, source, accountId ->
                        backStack.add(MovementForm(key.groupId, movementId, source?.name, accountId))
                    },
                    onOpenMovement = { movementId, source -> openMovementOver(key.groupId, movementId, source) },
                )
            }
            entry<EnvelopeDetail>(metadata = detailPane) { key ->
                EnvelopeDetailRoute(
                    groupId = key.groupId,
                    envelopeId = key.envelopeId,
                    onBack = { backStack.popToPrevious() },
                    onEdit = { backStack.add(EnvelopeForm(key.groupId, key.envelopeId)) },
                    onSeeAllMovements = { backStack.add(EnvelopeMovements(key.groupId, key.envelopeId)) },
                    onOpenTransfers = { backStack.add(EnvelopeTransfersOf(key.groupId, key.envelopeId)) },
                    onOpenMovement = { movementId, source -> openMovementOver(key.groupId, movementId, source) },
                    onOpenCommitment = { accountId, commitmentId ->
                        backStack.add(CommitmentDetail(key.groupId, accountId, commitmentId))
                    },
                )
            }
            entry<EnvelopeTransfersOf>(metadata = extraPane) { key ->
                EnvelopeTransfersRoute(
                    groupId = key.groupId,
                    envelopeId = key.envelopeId,
                    onBack = { backStack.popToPrevious() },
                    onNew = { backStack.add(EnvelopeTransferForm(key.groupId, null, toEnvelopeId = key.envelopeId)) },
                    onEdit = { transferId -> backStack.add(EnvelopeTransferForm(key.groupId, transferId)) },
                )
            }
            entry<EnvelopeTransferForm> { key ->
                EnvelopeTransferFormRoute(
                    groupId = key.groupId,
                    transferId = key.transferId,
                    toEnvelopeId = key.toEnvelopeId,
                    onClose = { backStack.popToPrevious() },
                )
            }
            entry<EnvelopeMovements>(metadata = extraPane) { key ->
                EnvelopeMovementsRoute(
                    groupId = key.groupId,
                    envelopeId = key.envelopeId,
                    onBack = { backStack.popToPrevious() },
                    onOpenMovementForm = { movementId, source ->
                        backStack.add(MovementForm(key.groupId, movementId, source?.name, null))
                    },
                    onOpenMovement = { movementId, source -> openMovementOver(key.groupId, movementId, source) },
                )
            }
            entry<MovementForm> { key ->
                MovementFormRoute(
                    groupId = key.groupId,
                    movementId = key.movementId,
                    source = key.source,
                    accountId = key.accountId,
                    prefill = MovementPrefill.of(
                        key.prefillKind, key.prefillFromAccountId, key.prefillToAccountId, key.prefillAmountCents,
                        key.prefillEnvelopeId, key.prefillNotes, key.prefillTagIds,
                    ),
                    onClose = { backStack.popToPrevious() },
                )
            }
            entry<MovementDetail>(metadata = detailPane) { key ->
                MovementDetailEntry(backStack, key.groupId, key.movementId, key.source, ::openRelated)
            }
            entry<MovementDetailOver>(metadata = extraPane) { key ->
                MovementDetailEntry(backStack, key.groupId, key.movementId, key.source, ::openRelated)
            }
            entry<GroupSettings>(metadata = detailPane) { key ->
                GroupSettingsRoute(
                    groupId = key.groupId,
                    onBack = { backStack.popToPrevious() },
                    onBackToGroups = { backStack.showOnlyGroups() },
                    onEditGroup = { backStack.add(GroupForm(key.groupId)) },
                    onOpenTags = { create -> backStack.add(Tags(key.groupId, startWithCreate = create)) },
                )
            }
            entry<Tags>(metadata = extraPane) { key ->
                TagsRoute(
                    groupId = key.groupId,
                    startWithCreate = key.startWithCreate,
                    onBack = { backStack.popToPrevious() },
                    onOpenMovements = { tagId -> backStack.add(TagMovements(key.groupId, tagId)) },
                )
            }
            entry<TagMovements>(metadata = extraPane) { key ->
                TagMovementsRoute(
                    groupId = key.groupId,
                    tagId = key.tagId,
                    onBack = { backStack.popToPrevious() },
                    onOpenMovementForm = { movementId, source ->
                        backStack.add(MovementForm(key.groupId, movementId, source?.name, null))
                    },
                    onOpenMovement = { movementId, source -> openMovementOver(key.groupId, movementId, source) },
                )
            }
            entry<GroupForm> { key ->
                GroupFormRoute(
                    groupId = key.groupId,
                    pickedTimeZone = pickedTimeZone,
                    onTimeZoneConsumed = { pickedTimeZone = null },
                    onClose = { backStack.popToPrevious() },
                    onPickTimeZone = { current -> backStack.add(TimeZonePicker(current)) },
                    onSaved = { savedId, created ->
                        // A new group opens at once as the root, as joining one does
                        if (created) backStack.openGroup(savedId) else backStack.popToPrevious()
                    },
                )
            }
            entry<AccountForm> { key ->
                AccountFormRoute(groupId = key.groupId, accountId = key.accountId, onClose = { backStack.popToPrevious() })
            }
            entry<CommitmentDetail>(metadata = extraPane) { key ->
                CommitmentDetailRoute(
                    groupId = key.groupId,
                    accountId = key.accountId,
                    commitmentId = key.commitmentId,
                    onBack = { backStack.popToPrevious() },
                    onEdit = { backStack.add(CommitmentForm(key.groupId, key.accountId, key.commitmentId)) },
                )
            }
            entry<CommitmentForm> { key ->
                CommitmentFormRoute(
                    groupId = key.groupId,
                    accountId = key.accountId,
                    commitmentId = key.commitmentId,
                    onClose = { backStack.popToPrevious() },
                )
            }
            entry<EnvelopeForm> { key ->
                EnvelopeFormRoute(groupId = key.groupId, envelopeId = key.envelopeId, onClose = { backStack.popToPrevious() })
            }
            entry<TimeZonePicker> { key ->
                TimeZonePickerRoute(
                    current = key.current,
                    onBack = { backStack.popToPrevious() },
                    onPicked = { id ->
                        pickedTimeZone = id
                        backStack.popToPrevious()
                    },
                )
            }
            entry<Profile>(metadata = detailPane) {
                ProfileRoute(
                    onBack = { backStack.popToPrevious() },
                    onDeleteAccount = { backStack.add(DeleteAccount) },
                )
            }
            // Full screen like a form: a one-step destructive flow, never a pane beside the list
            entry<DeleteAccount> {
                DeleteAccountRoute(
                    onBack = { backStack.popToPrevious() },
                    onOpenGroupSettings = { groupId -> backStack.add(GroupSettings(groupId)) },
                )
            }
        },
    )
}

/** Width of the list's own content (Group or Groups) when a detail is open beside it, in an expanded window. */
private val ListPaneWidth = 400.dp

/** The least width of the list beside its rail in a medium window. */
private val MinListPaneWidth = 280.dp

/** The group shell's navigation rail lives inside the list pane, so the pane is the rail plus [ListPaneWidth]. */
private val GroupRailWidth = 80.dp

/** The movement detail's wiring, the same in the detail pane and in the extra pane. */
@Composable
private fun MovementDetailEntry(
    backStack: MutableList<NavKey>,
    groupId: String,
    movementId: String,
    source: String,
    openRelated: (NavKey) -> Unit,
) {
    MovementDetailRoute(
        groupId = groupId,
        movementId = movementId,
        source = source,
        onBack = { backStack.popToPrevious() },
        onEdit = { m -> backStack.add(MovementForm(groupId, m.id, m.source.name, null)) },
        onDuplicate = { m ->
            val transfer = m.isAccountTransfer
            backStack.add(
                MovementForm(
                    groupId = groupId,
                    movementId = null,
                    source = null,
                    accountId = null,
                    prefillKind = when {
                        transfer -> EntryKind.Transfer.name
                        m.kind == MovementKind.Income -> EntryKind.Income.name
                        else -> EntryKind.Expense.name
                    },
                    prefillFromAccountId = m.accountId,
                    prefillToAccountId = m.counterAccountId,
                    prefillAmountCents = abs(m.amountCents),
                    prefillEnvelopeId = m.envelopeId,
                    prefillNotes = m.notes,
                    prefillTagIds = m.tagIds.takeIf { it.isNotEmpty() },
                ),
            )
        },
        onOpenAccount = { accountId -> openRelated(AccountDetail(groupId, accountId)) },
        onOpenEnvelope = { envelopeId -> openRelated(EnvelopeDetail(groupId, envelopeId)) },
        onOpenOrigin = { origin, accountId ->
            when (origin) {
                is MovementOrigin.Commitment -> backStack.add(CommitmentDetail(groupId, accountId, origin.id))
                is MovementOrigin.BankImport -> backStack.add(AccountMovements(groupId, accountId, origin.tagId))
            }
        },
    )
}

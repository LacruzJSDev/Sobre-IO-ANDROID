package dev.lacruzjs.sobreio.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldDefaults
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.MutableThreePaneScaffoldState
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.PaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldDestinationItem
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldPaneScope
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldRole
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldValue
import androidx.compose.material3.adaptive.layout.calculateThreePaneScaffoldValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

/** Metadata key holding an entry's pane in the list-detail scene ([listPane], [detailPane], [extraPane]). */
private const val PaneRoleKey: String = "dev.lacruzjs.sobreio.navigation.PaneRole"

/** Metadata key of the [DefaultDetail] entry: the page beside a tab with nothing open, which back cannot leave. */
private const val DefaultDetailKey: String = "dev.lacruzjs.sobreio.navigation.DefaultDetail"

/** Metadata key of a list entry that always has a detail beside it (the group: its tab's default page). */
private const val HasDefaultDetailKey: String = "dev.lacruzjs.sobreio.navigation.HasDefaultDetail"

/** Metadata of a list pane entry (Group, Groups): the root the details open beside. */
internal val listPane: Map<String, Any> = mapOf(PaneRoleKey to ListDetailPaneScaffoldRole.List)

/** Metadata of the list entry of a group: its right side is never empty, see [defaultDetailPane]. */
internal val listPaneWithDefault: Map<String, Any> = listPane + (HasDefaultDetailKey to true)

/** Metadata of a detail pane entry (account, envelope, settings, review, profile, the page of a card). */
internal val detailPane: Map<String, Any> = mapOf(PaneRoleKey to ListDetailPaneScaffoldRole.Detail)

/** Metadata of the [DefaultDetail] entry: a detail pane that is not on the real back stack, so back never leaves it. */
internal val defaultDetailPane: Map<String, Any> = detailPane + (DefaultDetailKey to true)

/** Metadata of an extra pane entry, opened from a detail (commitment, a filtered movements list, tags). */
internal val extraPane: Map<String, Any> = mapOf(PaneRoleKey to ListDetailPaneScaffoldRole.Extra)

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
private val NavEntry<*>.paneRole: ThreePaneScaffoldRole?
    get() = metadata[PaneRoleKey] as? ThreePaneScaffoldRole

/**
 * List-detail on windows wide enough for two panes (from medium, see [directive]); on a phone it gives no scene and the
 * single-pane strategy shows every screen as before.
 *
 * It is ONE scene per root (the list entry: a group or Groups), with or without a detail open, so NavDisplay never
 * cross-fades while details open and close: the scaffold moves the panes itself. A group is never alone: with no detail
 * open its tab's default page ([DefaultDetail], added to the stack that is shown) fills the right side, so closing a detail
 * only swaps the page. Groups has no default page: alone it takes the whole width (the library's own strategy would keep
 * an empty detail pane beside it) and opening a detail narrows it. Panes never animate: they appear in place, on navigation and
 * when the window changes size. System back from a detail pops it; the default page is not on the real stack, so back from
 * it is back from the list.
 *
 * [listWidth] is the list's width beside a detail (the display cutout at the window's start is added to it); null shares the
 * window in halves.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
internal class AdaptiveListDetail<T : Any>(
    private val directive: PaneScaffoldDirective,
    private val listWidth: Dp?,
) : SceneStrategy<T> {
    override fun SceneStrategyScope<T>.calculateScene(entries: List<NavEntry<T>>): Scene<T>? {
        if (directive.maxHorizontalPartitions < 2) return null
        if (entries.lastOrNull()?.paneRole == null) return null
        // The run of pane entries at the top of the stack; a full-screen entry (a form) below them ends it
        val paneEntries = entries.takeLastWhile { it.paneRole != null }
        val list = paneEntries.lastOrNull { it.paneRole == ListDetailPaneScaffoldRole.List } ?: return null
        val scaffoldEntries = paneEntries.drop(paneEntries.indexOf(list))
        // The default page is shown, not navigated to: nothing is behind it, so back leaves the group like the list did
        val defaultOnTop = entries.last().metadata[DefaultDetailKey] == true
        return ListDetailScene(
            listEntry = list,
            entries = scaffoldEntries,
            previousEntries = if (defaultOnTop) emptyList() else entries.dropLast(1),
            backEnabled = !defaultOnTop,
            directive = directive,
            listWidth = listWidth,
            onBack = onBack,
        )
    }
}

/** NavDisplay keeps a scene while its class and key stay: the key is the root, so a group and Groups animate apart. */
private data class ListDetailKey(val listContentKey: Any)

private data class ListDetailInfo(val key: Any, val entries: List<NavEntry<*>>) : NavigationEventInfo()

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
private class ListDetailScene<T : Any>(
    private val listEntry: NavEntry<T>,
    override val entries: List<NavEntry<T>>,
    override val previousEntries: List<NavEntry<T>>,
    private val backEnabled: Boolean,
    private val directive: PaneScaffoldDirective,
    private val listWidth: Dp?,
    private val onBack: () -> Unit,
) : Scene<T> {
    override val key: Any = ListDetailKey(listEntry.contentKey)

    // The list entry's metadata, so a root's own transition (Groups arrives like a back) applies when the root changes
    override val metadata: Map<String, Any> = listEntry.metadata

    // The strategy builds the scene only from entries that have a pane role, so none is dropped here
    private val history = entries.mapNotNull { entry ->
        entry.paneRole?.let { ThreePaneScaffoldDestinationItem(it, entry.contentKey) }
    }

    private val scaffoldValue: ThreePaneScaffoldValue = valueFor(history)

    /** What back leads to inside this scene, or null when back leaves it (the list alone: back leaves the app). */
    private val previousValue: ThreePaneScaffoldValue? =
        if (backEnabled && history.size > 1) valueFor(history.dropLast(1)).takeIf { it != scaffoldValue } else null

    /** The list has a default page beside it (a group): it is never laid out alone, whatever the history says. */
    private val listHasDefault: Boolean = listEntry.metadata[HasDefaultDetailKey] == true

    /**
     * A list alone (Groups) is laid out with a single partition, so it fills the window instead of leaving an empty
     * detail. A group is not alone: its default page takes the detail pane when no other detail is open.
     */
    private fun valueFor(history: List<ThreePaneScaffoldDestinationItem<Any>>): ThreePaneScaffoldValue {
        val listAlone = !listHasDefault && history.all { it.pane == ListDetailPaneScaffoldRole.List }
        return calculateThreePaneScaffoldValue(
            maxHorizontalPartitions = if (listAlone) 1 else directive.maxHorizontalPartitions,
            adaptStrategies = ListDetailPaneScaffoldDefaults.adaptStrategies(),
            destinationHistory = history,
        )
    }

    override val content: @Composable () -> Unit = { Content() }

    @Composable
    private fun Content() {
        val value = scaffoldValue
        // Remembered by position: NavDisplay keeps this slot while the key stays. Panes never animate (decided 2026-12:
        // they appear in place, on navigation and when the window changes size), so the state always snaps to the value
        val scaffoldState = remember { MutableThreePaneScaffoldState(value) }
        LaunchedEffect(value) { scaffoldState.snapTo(value) }

        val detail = entries.lastOrNull { it.paneRole == ListDetailPaneScaffoldRole.Detail }
        val extra = entries.lastOrNull { it.paneRole == ListDetailPaneScaffoldRole.Extra }

        // System back from a detail pops it; there is no scrubbing of the panes, since they do not move
        val info = remember(key, entries) { ListDetailInfo(key, entries) }
        val gestureState = rememberNavigationEventState(currentInfo = info)
        NavigationBackHandler(state = gestureState, isBackEnabled = previousValue != null, onBackCompleted = onBack)

        // The list pane is at least as wide as the start inset (display cutout) that sits beside it, so its content
        // keeps the width asked for
        val startInset = WindowInsets.safeDrawing.asPaddingValues().let {
            val direction = LocalLayoutDirection.current
            if (direction == LayoutDirection.Ltr) it.calculateLeftPadding(direction) else it.calculateRightPadding(direction)
        }
        ListDetailPaneScaffold(
            directive = directive,
            scaffoldState = scaffoldState,
            listPane = { Pane(listEntry, ListDetailPaneScaffoldRole.List, value, listWidthModifier(startInset)) },
            detailPane = { Pane(detail, ListDetailPaneScaffoldRole.Detail, value) },
            extraPane = { Pane(extra, ListDetailPaneScaffoldRole.Extra, value) },
        )
    }

    private fun ThreePaneScaffoldPaneScope.listWidthModifier(startInset: Dp): Modifier =
        if (listWidth != null) Modifier.preferredWidth(listWidth + startInset) else Modifier.preferredWidth(0.5f)

    /**
     * A pane. The screens pad themselves by the window's horizontal insets (display cutout, system bars), which every
     * pane would repeat: the detail would be pushed in from the list's edge by the cutout that is only at the window's
     * start. A pane consumes the side that another visible pane sits on, so the insets stay at the window's edges.
     */
    @Composable
    private fun ThreePaneScaffoldPaneScope.Pane(
        entry: NavEntry<T>?,
        role: ThreePaneScaffoldRole,
        value: ThreePaneScaffoldValue,
        modifier: Modifier = Modifier,
    ) {
        val order: List<ThreePaneScaffoldRole> =
            listOf(ListDetailPaneScaffoldRole.List, ListDetailPaneScaffoldRole.Detail, ListDetailPaneScaffoldRole.Extra)
        val index = order.indexOf(role)
        val paneBefore = order.take(index).any { value[it] == PaneAdaptedValue.Expanded }
        val paneAfter = order.drop(index + 1).any { value[it] == PaneAdaptedValue.Expanded }
        val consumed = when {
            paneBefore && paneAfter -> WindowInsetsSides.Horizontal
            paneBefore -> WindowInsetsSides.Start
            paneAfter -> WindowInsetsSides.End
            else -> null
        }
        val insets = if (consumed != null) modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(consumed)) else modifier
        AnimatedPane(
            modifier = insets,
            enterTransition = EnterTransition.None,
            exitTransition = ExitTransition.None,
            boundsAnimationSpec = snap(),
        ) {
            entry?.Content()
        }
    }
}

package dev.lacruzjs.sobreio.navigation

import androidx.navigation3.runtime.NavKey
import dev.lacruzjs.sobreio.domain.model.MovementFilter
import dev.lacruzjs.sobreio.ui.group.GroupTab

/**
 * Back stack the signed-in app starts with: the last group the user opened, alone, or Groups when there is none. A group
 * is a root, not a page above Groups: back from it never lands on Groups, which only opens from the group's menu button.
 */
fun initialBackStack(lastGroupId: String?): List<NavKey> =
    if (lastGroupId == null) listOf(Groups) else listOf(Group(lastGroupId))

/** Opens [groupId] as the new root: whatever was on the stack (Groups, another group) goes away. */
fun MutableList<NavKey>.openGroup(groupId: String) {
    clear()
    add(Group(groupId))
}

/**
 * Only Groups is left, as the root: the group's menu button, or a group that is gone (deleted, left, no longer a
 * member). Groups has no back: one moves on from it by picking a group. It stays a screen of its own, so a wide layout
 * can later show it as a pane beside the group.
 */
fun MutableList<NavKey>.showOnlyGroups() {
    clear()
    add(Groups)
}

/** Back one screen; the root (a group or Groups) stays, so back from it leaves the app instead. */
fun MutableList<NavKey>.popToPrevious() {
    if (size > 1) removeAt(lastIndex)
}

/**
 * Whether this key is shown in a detail or extra pane of the list-detail scene (see `AppNavigation`): an account,
 * envelope, group settings, review or profile detail, the page of a card, and the lower levels that open above them. A list pane (Group,
 * Groups) and the full-screen forms are not.
 */
fun NavKey.isPaneDetail(): Boolean = when (this) {
    is AccountDetail, is EnvelopeDetail, is GroupSettings, is GroupReview, Profile,
    is GroupProjection, is AccountsTotal, is MovementsReport,
    is CommitmentDetail, is MovementDetail, is MovementDetailOver, is AccountMovements, is EnvelopeMovements, is EnvelopeTransfersOf, is Tags, is TagMovements,
    -> true
    else -> false
}

/**
 * Opens [detail] in the detail pane: whatever detail (and extra pane) the list already has open is replaced, so choosing
 * another account or envelope beside an open one never stacks details. On a phone the list is only on top of the stack
 * when no detail is open, so this is a plain push there.
 */
fun MutableList<NavKey>.openDetail(detail: NavKey) {
    closeDetails()
    add(detail)
}

/**
 * Closes whatever detail (and extra pane) is open beside the list, leaving the list alone: changing the group's tab, since
 * an account's detail makes no sense beside the envelopes. On a phone the list is only on top when nothing is open, so
 * this does nothing there.
 */
fun MutableList<NavKey>.closeDetails() {
    while (size > 1 && last().isPaneDetail()) removeAt(lastIndex)
}

/**
 * What a window with two panes shows beside the group's [tab] when the tab has no detail open (a [DefaultDetail]): the page
 * of the tab's card. Group: the projection of "Free at the end of the period". Accounts: the total in accounts. Envelopes:
 * the detail of "Unassigned" (its id is known once the tab has read the list). Movements: the report of the list's filter
 * ([movementsFilter] is the one whose rows are on screen). Until the tab knows, the page is null (a skeleton).
 */
fun defaultDetail(
    groupId: String,
    tab: GroupTab,
    unassignedEnvelopeId: String?,
    movementsFilter: MovementFilter?,
): DefaultDetail = DefaultDetail(
    groupId,
    when (tab) {
        GroupTab.Group -> GroupProjection(groupId)
        GroupTab.Accounts -> AccountsTotal(groupId)
        GroupTab.Envelopes -> unassignedEnvelopeId?.let { EnvelopeDetail(groupId, it) }
        GroupTab.Movements -> movementsFilter?.let { MovementsReport(groupId, it) }
    },
)

/**
 * The stack to show when the window has two panes: this one, with [default] right above the group when nothing is open
 * beside its tab, so the right side is never empty. "Nothing open beside it" means no pane detail above the group: either
 * the group is alone on top, or only full-screen entries (a form, the time zone picker, the bank import) sit above it.
 * In the second case the default page stays UNDER them (`[Group, DefaultDetail, Form]`), so closing the form is a plain
 * pop for NavDisplay (it animates back, not forward: with the default appended only on a lone group the shown stack went
 * from `[Group, Form]` to `[Group, DefaultDetail]`, same size and diverging, which NavDisplay takes for a forward move),
 * the back gesture previews the group with its default page, and that page is not built again when the form closes.
 * Opening a detail replaces it and closing the detail brings it back, with nothing to pop: the real back stack never
 * holds it, so back from it is back from the group (leave the app). Without a default (a phone) the stack is shown as it is.
 */
fun List<NavKey>.withDefaultDetail(default: DefaultDetail?): List<NavKey> {
    if (default == null) return this
    val group = indexOfLast { it is Group }
    if (group < 0 || drop(group + 1).any { it.isPaneDetail() }) return this
    return take(group + 1) + default + drop(group + 1)
}

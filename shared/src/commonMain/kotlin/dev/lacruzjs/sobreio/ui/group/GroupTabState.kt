package dev.lacruzjs.sobreio.ui.group

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import dev.lacruzjs.sobreio.domain.model.MovementFilter

/**
 * What the group's tabs and the page beside them must agree on, held above the group's entry (by `AppNavigation`) because
 * the page a tablet shows beside the tab with nothing open depends on it: which tab is selected, the id of the system
 * "Unassigned" envelope (the Envelopes tab's page is its detail) and the filter whose rows the Movements tab shows (its page
 * is that filter's report). The tabs publish the last two when they know them.
 */
@Stable
class GroupTabState(initialTab: GroupTab = GroupTab.Group) {
    var tab: GroupTab by mutableStateOf(initialTab)

    /** Set by the Envelopes tab once it has read the list; null until then. */
    var unassignedEnvelopeId: String? by mutableStateOf(null)

    /** Set by the Movements tab: the filter of the rows on screen; null until its first page. */
    var movementsFilter: MovementFilter? by mutableStateOf(null)

    companion object {
        /** Saved as the tab's position: it is the one thing the platform savers are sure to handle. The rest is read again. */
        val Saver: Saver<GroupTabState, Any> = listSaver(
            save = { listOf(it.tab.ordinal) },
            restore = { GroupTabState(GroupTab.entries[it[0]]) },
        )
    }
}

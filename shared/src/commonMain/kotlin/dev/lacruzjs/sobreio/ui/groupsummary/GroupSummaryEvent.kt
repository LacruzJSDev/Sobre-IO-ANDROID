package dev.lacruzjs.sobreio.ui.groupsummary

import kotlinx.datetime.LocalDate
import dev.lacruzjs.sobreio.domain.model.AheadRange
import dev.lacruzjs.sobreio.domain.model.GroupWarning
import dev.lacruzjs.sobreio.domain.model.TransferSuggestion

sealed interface GroupSummaryEvent {
    /** The open group loaded: its currency and whether the user may review due dates. Sent by the Route. */
    data class GroupLoaded(val currencyCode: String, val canRecord: Boolean) : GroupSummaryEvent

    /** Read everything again; sent when the group shell or the tab is shown, and by the retry button. */
    data object Refresh : GroupSummaryEvent

    /** Reads only the due dates to review: the badge of the Group tab while another tab is on display. */
    data object RefreshPending : GroupSummaryEvent

    /** "Look until": the group's figures up to that day (`group_outlook(p_until)`); cleared hides them. */
    data class LookAheadSelected(val day: LocalDate) : GroupSummaryEvent
    data object LookAheadCleared : GroupSummaryEvent

    /** The zoomed free-money chart's chips: how many periods the projection looks ahead (D-59). */
    data class AheadRangeSelected(val range: AheadRange) : GroupSummaryEvent

    /** Handled by the Route, which opens the review screen. */
    data object ReviewClicked : GroupSummaryEvent

    /** Handled by the Route, which opens the envelope, the account or the Envelopes tab. */
    data class WarningClicked(val warning: GroupWarning) : GroupSummaryEvent

    /**
     * "Transfer" next to a suggestion of the plan: handled by the Route, which opens the movement form already filled as a
     * transfer. Nothing is written from the tab.
     */
    data class TransferClicked(val suggestion: TransferSuggestion) : GroupSummaryEvent

    /** Handled by the Route, which opens the envelope's detail. */
    data class SpendingClicked(val envelopeId: String) : GroupSummaryEvent

    /** Handled by the Route, which selects the Envelopes tab. */
    data object SeeAllEnvelopesClicked : GroupSummaryEvent
}

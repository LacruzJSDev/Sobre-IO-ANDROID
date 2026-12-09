package dev.lacruzjs.sobreio.ui.groupprojection

import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.domain.model.AheadRange
import dev.lacruzjs.sobreio.domain.model.FreePoint
import dev.lacruzjs.sobreio.domain.model.GroupOutlook
import kotlinx.datetime.LocalDate

/** The page of the Group tab's card: the projection of "Free at the end of the period", its table and "Look ahead". */
data class GroupProjectionUiState(
    val currencyCode: String = "EUR",
    /** The group's today. */
    val today: LocalDate? = null,
    /**
     * `group_free_projection`: the free money day by day, from today to the end of [aheadRange] periods (D-59), so the
     * chart never shrinks to a dot on the last day of the period.
     */
    val freeProjection: List<FreePoint> = emptyList(),
    /** How many periods the projection looks ahead; the chips change it. */
    val aheadRange: AheadRange = AheadRange.ThreePeriods,
    /** The first day of each later period inside the chart, for its dotted lines. */
    val periodStarts: List<LocalDate> = emptyList(),
    /** A new range of the chart is on its way: the old one stays, faded. */
    val isChartLoading: Boolean = false,
    /** "Look until": the chosen day and `group_outlook` up to it (null until the database answers). */
    val lookAheadDay: LocalDate? = null,
    val lookAhead: GroupOutlook? = null,
    /** True until the first load ends; later refreshes keep showing the page. */
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: AppError? = null,
    /** Failure of reading again, or of a look ahead, while there is content to show. */
    val actionError: AppError? = null,
)

sealed interface GroupProjectionEvent {
    /** Read everything again; sent when the page is shown, on a remote change and by the retry button. */
    data object Refresh : GroupProjectionEvent

    /** The chips: how many periods the projection looks ahead (D-59). */
    data class AheadRangeSelected(val range: AheadRange) : GroupProjectionEvent

    /** "Look until": the group's figures up to that day (`group_outlook(p_until)`); cleared hides them. */
    data class LookAheadSelected(val day: LocalDate) : GroupProjectionEvent
    data object LookAheadCleared : GroupProjectionEvent
}

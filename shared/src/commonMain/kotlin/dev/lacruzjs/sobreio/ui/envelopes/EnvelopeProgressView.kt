// Envelopes list and detail: an envelope's single progress track and the one line under it, as `envelope_progress` returns them (D-61).

package dev.lacruzjs.sobreio.ui.envelopes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.lacruzjs.sobreio.domain.model.EnvelopeProgress
import dev.lacruzjs.sobreio.domain.model.EnvelopePurpose
import dev.lacruzjs.sobreio.domain.model.PaymentState
import dev.lacruzjs.sobreio.domain.model.ProgressState
import dev.lacruzjs.sobreio.domain.model.SpendingPace
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.envelope_progress_bills_covers
import dev.lacruzjs.sobreio.generated.resources.envelope_progress_bills_unregistered
import dev.lacruzjs.sobreio.generated.resources.envelope_progress_monthly_ahead
import dev.lacruzjs.sobreio.generated.resources.envelope_progress_monthly_spent
import dev.lacruzjs.sobreio.generated.resources.envelope_progress_monthly_spent_daily
import dev.lacruzjs.sobreio.generated.resources.envelope_progress_overspent
import dev.lacruzjs.sobreio.generated.resources.envelope_progress_pending
import dev.lacruzjs.sobreio.generated.resources.envelope_progress_savings_idle
import dev.lacruzjs.sobreio.generated.resources.envelope_progress_savings_months
import dev.lacruzjs.sobreio.generated.resources.row_subtitle
import dev.lacruzjs.sobreio.ui.format.formatMoney
import dev.lacruzjs.sobreio.ui.format.formatMonthShort
import dev.lacruzjs.sobreio.ui.theme.LocalMoneyColors
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

private val TrackHeight = 6.dp
private val SegmentGap = 3.dp

/** One piece of a [ProgressTrack]: it takes [weight] of the width. */
private class TrackSegment(val weight: Float, val color: Color)

/**
 * The track of 6 dp and the single muted line under an envelope's name; what the track means depends on the type (D-61):
 * monthly shows spent against the budget with a mark for today, bills one piece per payment, savings one per period,
 * and a free envelope has no track. Draws only what the database sent.
 */
@Composable
internal fun EnvelopeProgressView(progress: EnvelopeProgress, currencyCode: String, languageTag: String) {
    val colors = LocalMoneyColors.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    val money = { cents: Long -> formatMoney(cents, currencyCode, languageTag) }
    val overspent = progress.state == ProgressState.Overspent

    var segments: List<TrackSegment>? = null
    var marker: Float? = null
    var text: String? = null
    var tone = muted
    var gap = false

    when (progress.purpose) {
        EnvelopePurpose.Monthly -> {
            val budget = progress.budgetCents
            val spent = progress.spentCents
            if (budget != null && spent != null) {
                val ahead = progress.pace == SpendingPace.Ahead
                val share = if (budget > 0) (spent.toDouble() / budget).toFloat().coerceIn(0f, 1f) else 0f
                val fill = when {
                    overspent -> colors.negative
                    ahead -> colors.attention
                    else -> muted.copy(alpha = 0.55f)
                }
                segments = listOf(TrackSegment(share, fill), TrackSegment(1f - share, track))
                marker = progress.elapsedFraction
                val daily = progress.dailyLeftCents
                text = when {
                    ahead && daily != null -> stringResource(Res.string.envelope_progress_monthly_ahead, money(daily))
                    daily != null -> stringResource(
                        Res.string.envelope_progress_monthly_spent_daily, money(spent), money(budget), money(daily),
                    )
                    else -> stringResource(Res.string.envelope_progress_monthly_spent, money(spent), money(budget))
                }
                if (ahead) tone = colors.attention
            }
        }
        EnvelopePurpose.Bills -> {
            val payments = progress.payments.orEmpty()
            if (payments.isNotEmpty()) {
                gap = true
                segments = payments.map {
                    TrackSegment(
                        1f,
                        when (it.state) {
                            PaymentState.Overdue -> colors.attention
                            PaymentState.Paid, PaymentState.Reserved -> colors.inflow
                            PaymentState.Later -> colors.inflow.copy(alpha = 0.35f)
                        },
                    )
                }
                val overdue = payments.firstOrNull { it.state == PaymentState.Overdue }
                if (overdue != null) {
                    text = stringResource(Res.string.envelope_progress_bills_unregistered, overdue.name)
                    tone = colors.attention
                } else {
                    text = stringResource(Res.string.envelope_progress_bills_covers, formatMonthShort(payments.first().due, languageTag))
                }
            }
        }
        EnvelopePurpose.Savings -> {
            val periods = progress.contributions.orEmpty()
            if (periods.isNotEmpty()) {
                gap = true
                segments = periods.map { TrackSegment(1f, if (it.contributedCents > 0) colors.inflow else track) }
                val last = periods.last()
                val month = formatMonthShort(last.periodStart, languageTag)
                val months = periods.count { it.contributedCents > 0 }
                text = if (last.contributedCents > 0) {
                    pluralStringResource(Res.plurals.envelope_progress_savings_months, months, money(last.contributedCents), month, months)
                } else {
                    stringResource(Res.string.envelope_progress_savings_idle, month)
                }
            }
        }
        else -> Unit
    }
    // Spent more than it held: the line says so in the negative colour, as it always did
    if (overspent) {
        text = stringResource(Res.string.envelope_progress_overspent, money(abs(progress.currentCents)))
        tone = colors.negative
    }
    val pending = if (progress.pending > 0) stringResource(Res.string.envelope_progress_pending, progress.pending) else null
    if (segments == null && text == null && pending == null) return

    if (segments != null) ProgressTrack(segments, marker, gap)
    if (text == null && pending == null) return
    val separator = stringResource(Res.string.row_subtitle, "", "")
    Text(
        text = buildAnnotatedString {
            if (text != null) withStyle(SpanStyle(color = tone)) { append(text) }
            if (pending != null) {
                if (text != null) withStyle(SpanStyle(color = muted)) { append(separator) }
                withStyle(SpanStyle(color = muted)) { append(pending) }
            }
        },
        style = MaterialTheme.typography.bodySmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = if (segments != null) 6.dp else 2.dp),
    )
}

/**
 * The 6 dp track in pieces. With [gap] each piece is its own rounded bar 3 dp from the next (bills, savings); without it
 * the pieces form one rounded bar. [marker], 0..1, draws the thin vertical mark of today.
 */
@Composable
private fun ProgressTrack(segments: List<TrackSegment>, marker: Float?, gap: Boolean) {
    Box(modifier = Modifier.padding(top = 6.dp).fillMaxWidth().height(TrackHeight + 6.dp), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(TrackHeight)
                .then(if (gap) Modifier else Modifier.clip(RoundedCornerShape(50))),
            horizontalArrangement = Arrangement.spacedBy(if (gap) SegmentGap else 0.dp),
        ) {
            segments.filter { it.weight > 0f }.forEach { piece ->
                Box(
                    modifier = Modifier
                        .weight(piece.weight)
                        .fillMaxHeight()
                        .clip(if (gap) RoundedCornerShape(50) else RoundedCornerShape(0.dp))
                        .background(piece.color),
                )
            }
        }
        if (marker != null) {
            Box(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                Box(modifier = Modifier.fillMaxWidth(marker).fillMaxHeight()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(2.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.onSurface),
                    )
                }
            }
        }
    }
}

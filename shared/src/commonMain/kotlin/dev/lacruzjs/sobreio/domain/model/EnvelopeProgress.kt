package dev.lacruzjs.sobreio.domain.model

import kotlinx.datetime.LocalDate

/** How an envelope stands against what its type asks of it, as `envelope_progress` says (D-46). */
enum class ProgressState {
    /** Monthly: [EnvelopeProgress.currentCents] is what is left of [EnvelopeProgress.goalCents] this period. */
    Remaining,

    /** Bills: reserved so far of the amount of the next payment only. */
    Reserving,

    /** Bills: every payment due this period is registered. */
    Paid,

    /** Savings: assigned this period against the monthly contribution. */
    Contributing,

    /** The balance is below zero; [EnvelopeProgress.currentCents] is that balance. */
    Overspent,

    /** Nothing to measure: no bar. */
    None,
}

/** Monthly: whether spending runs ahead of the days gone by (`pace`, D-61). */
enum class SpendingPace { Ahead, OnTrack }

/** State of one payment of a bills envelope (D-61). */
enum class PaymentState { Paid, Overdue, Reserved, Later }

/** One payment due inside the period of a bills envelope; [commitmentId] is the commitment it belongs to. */
data class BillPayment(
    val name: String,
    val due: LocalDate,
    val amountCents: Long,
    val state: PaymentState,
    val commitmentId: String? = null,
)

/** What a savings envelope was assigned in the period that starts on [periodStart]. */
data class Contribution(val periodStart: LocalDate, val contributedCents: Long)

/** One row of `envelope_progress`. The app sums nothing: the bar only clamps current/goal to 0..1. */
data class EnvelopeProgress(
    val envelopeId: String,
    val purpose: EnvelopePurpose?,
    val state: ProgressState,
    val currentCents: Long,
    val goalCents: Long,
    /** Bills: the due date of the payment the bar follows (the earliest unresolved one). */
    val nextDue: LocalDate? = null,
    /** Bills in [ProgressState.Paid]: the date of the latest payment of the period. */
    val paidOn: LocalDate? = null,
    /** Due dates nobody has registered or skipped yet, pointing at this envelope. */
    val pending: Int = 0,
    /** Bills: the due date of the payment after [nextDue] (or after the paid ones), null when there is none. */
    val followingDue: LocalDate? = null,
    /** Monthly: spent this period, positive (D-61). */
    val spentCents: Long? = null,
    /** Monthly: what was available this period (opening balance plus assigned). */
    val budgetCents: Long? = null,
    /** Monthly: share of the period gone by, 0..1. */
    val elapsedFraction: Float? = null,
    val pace: SpendingPace? = null,
    /** Monthly: what is left per remaining day; null once the period ended. */
    val dailyLeftCents: Long? = null,
    /** Bills: one entry per payment due this period, by date; null for other types. */
    val payments: List<BillPayment>? = null,
    /** Savings: the last periods, oldest first; null for other types. */
    val contributions: List<Contribution>? = null,
) {
    /** Fill of the bar, 0..1: a display clamp of the two database figures, not a balance computation. */
    val fraction: Float
        get() = when {
            state == ProgressState.Paid || state == ProgressState.Overspent -> 1f
            goalCents <= 0L -> 0f
            else -> (currentCents.toDouble() / goalCents.toDouble()).toFloat().coerceIn(0f, 1f)
        }

    /** Whether a bar is drawn. */
    val hasBar: Boolean get() = state != ProgressState.None
}

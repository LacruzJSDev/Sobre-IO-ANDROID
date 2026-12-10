package dev.lacruzjs.sobreio.ui.movementform

import dev.lacruzjs.sobreio.domain.model.EntryKind

/**
 * What a screen that opens the movement form already knows (the Group tab's transfer suggestions): the kind, the accounts
 * and the amount. Only applied when creating; the user reviews everything and saves, the date is the group's today.
 */
data class MovementPrefill(
    val kind: EntryKind,
    val fromAccountId: String?,
    val toAccountId: String?,
    val amountCents: Long?,
    /** A copied movement's envelope, notes and tags (only for an expense or income); the date stays today. */
    val envelopeId: String? = null,
    val notes: String? = null,
    val tagIds: Set<String> = emptySet(),
) {
    companion object {
        /** The prefill described by the route's optional fields, or null when there is none (or its kind is unknown). */
        fun of(
            kind: String?,
            fromAccountId: String?,
            toAccountId: String?,
            amountCents: Long?,
            envelopeId: String? = null,
            notes: String? = null,
            tagIds: List<String>? = null,
        ): MovementPrefill? {
            val entryKind = EntryKind.entries.firstOrNull { it.name == kind } ?: return null
            return MovementPrefill(entryKind, fromAccountId, toAccountId, amountCents, envelopeId, notes, tagIds.orEmpty().toSet())
        }
    }
}

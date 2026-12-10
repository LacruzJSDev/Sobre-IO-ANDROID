package dev.lacruzjs.sobreio.domain.model

/** Where a movement came from when it was not typed in by hand: a commitment's due date or a bank statement import. */
sealed interface MovementOrigin {
    /** The due date of commitment [id] that this movement settled. */
    data class Commitment(val id: String, val name: String) : MovementOrigin

    /** The import [id] of a bank statement ([fileName] may be unknown); [tagId] is the tag its rows carry, if any. */
    data class BankImport(val id: String, val fileName: String?, val tagId: String?) : MovementOrigin
}

/**
 * One movement as its own screen shows it (`MovementDetailRepository`): the row in the shape the list uses ([movement],
 * signed as the group ledger sends it: an account transfer is the source's `TransferOut` row) plus where it came from.
 */
data class MovementWithOrigin(val movement: Movement, val origin: MovementOrigin?)

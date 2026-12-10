package dev.lacruzjs.sobreio.ui.movementdetail

import dev.lacruzjs.sobreio.data.repository.MovementRepository
import dev.lacruzjs.sobreio.domain.model.Movement
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.contribution_deleted
import dev.lacruzjs.sobreio.generated.resources.movement_deleted
import dev.lacruzjs.sobreio.ui.undo.UndoableAction
import kotlin.math.abs

/**
 * The Undo of deleting [movement], the same wherever a screen can delete one (the Movements lists, and the account and
 * envelope details when their movement's own screen asked for it): the void is written only when the snackbar ends
 * without Undo. A contribution leg voids the whole contribution (both legs, in both groups) with `void_group_transfer`;
 * the other leg lives in the other group's ledger. [restore] puts the row back in the screen's list.
 */
fun movementDeleteAction(movement: Movement, movements: MovementRepository, restore: () -> Unit) = UndoableAction(
    message = if (movement.isGroupTransfer) Res.string.contribution_deleted else Res.string.movement_deleted,
    argument = "",
    amountCents = abs(movement.amountCents),
    commit = {
        if (movement.isGroupTransfer) movements.voidGroupTransfer(movement) else movements.voidMovement(movement)
    },
    // The void is only written at the end of the snackbar, so undoing has nothing to revert
    undo = { Result.success(Unit) },
    restore = restore,
)

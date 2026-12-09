package dev.lacruzjs.sobreio.data.repository

import dev.lacruzjs.sobreio.data.remote.safeCall
import dev.lacruzjs.sobreio.domain.error.AppError

/**
 * A void whose row is already voided is done, not a failure: the database refuses to change a voided row (FZ005), and
 * the screen would otherwise put back a row that is gone (a delete committed twice, or voided by another member).
 */
internal suspend fun voidOnce(block: suspend () -> Unit): Result<Unit> =
    safeCall { block() }.alreadyVoidedIsDone()

internal fun Result<Unit>.alreadyVoidedIsDone(): Result<Unit> =
    recoverCatching { error -> if (error is AppError.BusinessRule && error.code == "FZ005") Unit else throw error }


package dev.lacruzjs.sobreio.data.repository

import dev.lacruzjs.sobreio.domain.model.MovementWithOrigin
import dev.lacruzjs.sobreio.domain.model.MovementSource

/**
 * The single-movement read behind the movement detail screen. Plain table reads (no RPC), so every write to the ledger
 * invalidates it. A voided or unknown row is [dev.lacruzjs.sobreio.domain.error.AppError.NotFound].
 */
interface MovementDetailRepository {
    suspend fun getDetail(id: String, source: MovementSource): Result<MovementWithOrigin>
}

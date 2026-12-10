package dev.lacruzjs.sobreio.fake

import dev.lacruzjs.sobreio.data.repository.MovementDetailRepository
import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.domain.model.MovementSource
import dev.lacruzjs.sobreio.domain.model.MovementWithOrigin

class FakeMovementDetailRepository(var rows: List<MovementWithOrigin> = emptyList()) : MovementDetailRepository {

    val calls = mutableListOf<String>()
    var failure: Throwable? = null

    override suspend fun getDetail(id: String, source: MovementSource): Result<MovementWithOrigin> {
        calls += "getDetail($id, ${source.name})"
        failure?.let { return Result.failure(it) }
        return rows.firstOrNull { it.movement.id == id && it.movement.source == source }
            ?.let { Result.success(it) } ?: Result.failure(AppError.NotFound)
    }
}

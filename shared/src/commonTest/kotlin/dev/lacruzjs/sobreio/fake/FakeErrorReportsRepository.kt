package dev.lacruzjs.sobreio.fake

import dev.lacruzjs.sobreio.data.repository.ErrorReportsRepository
import dev.lacruzjs.sobreio.domain.error.AppError

class FakeErrorReportsRepository(var enabled: Boolean = true) : ErrorReportsRepository {
    var failNextChange = false
    val changes = mutableListOf<Boolean>()

    override suspend fun isEnabled(): Result<Boolean> = Result.success(enabled)

    override suspend fun setEnabled(enabled: Boolean): Result<Boolean> {
        if (failNextChange) {
            failNextChange = false
            return Result.failure(AppError.Network)
        }
        changes += enabled
        this.enabled = enabled
        return Result.success(enabled)
    }
}

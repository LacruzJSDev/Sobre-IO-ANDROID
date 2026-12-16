package dev.lacruzjs.sobreio.data.repository

/**
 * Whether the signed-in person lets the app send error reports (D-62, GDPR art. 21). The choice lives in the database,
 * so it holds on every device. Failures are [dev.lacruzjs.sobreio.domain.error.AppError]s.
 */
interface ErrorReportsRepository {

    /** True unless the person objected. */
    suspend fun isEnabled(): Result<Boolean>

    /** Allows or objects; objecting also deletes the reports already stored. Returns the choice now in force. */
    suspend fun setEnabled(enabled: Boolean): Result<Boolean>
}

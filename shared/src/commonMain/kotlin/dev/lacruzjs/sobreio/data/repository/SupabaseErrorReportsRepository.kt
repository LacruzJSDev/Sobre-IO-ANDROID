package dev.lacruzjs.sobreio.data.repository

import dev.lacruzjs.sobreio.data.errors.ErrorReporter
import dev.lacruzjs.sobreio.data.remote.safeCall
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Every answer also tells [ErrorReporter], so it stops queueing (and drops its queue) as soon as the person objects. */
class SupabaseErrorReportsRepository(
    client: SupabaseClient,
    private val reporter: ErrorReporter = ErrorReporter,
) : ErrorReportsRepository {

    private val postgrest = client.postgrest

    override suspend fun isEnabled(): Result<Boolean> = safeCall {
        postgrest.rpc("error_reports_enabled").decodeAs<Boolean>()
    }.onSuccess(reporter::setEnabled)

    override suspend fun setEnabled(enabled: Boolean): Result<Boolean> = safeCall {
        postgrest.rpc("set_error_reports", buildJsonObject { put("p_enabled", enabled) }).decodeAs<Boolean>()
    }.onSuccess(reporter::setEnabled)
}

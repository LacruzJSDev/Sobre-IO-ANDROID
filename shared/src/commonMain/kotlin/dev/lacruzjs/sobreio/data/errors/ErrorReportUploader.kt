package dev.lacruzjs.sobreio.data.errors

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Sends one batch of reports; returns how many the database stored. Throws when the call fails. */
fun interface ErrorReportSender {
    suspend fun send(reports: List<ErrorReport>): Int
}

/** Whether the signed-in person lets the app send reports (they may object, GDPR art. 21). Throws when the call fails. */
fun interface ErrorReportConsent {
    suspend fun enabled(): Boolean
}

/** [ErrorReportSender] through `report_client_errors` and [ErrorReportConsent] through `error_reports_enabled` (D-62). */
class SupabaseErrorReportSender(private val supabase: SupabaseClient) : ErrorReportSender, ErrorReportConsent {
    private val json = Json { encodeDefaults = false; explicitNulls = false }

    override suspend fun enabled(): Boolean = supabase.postgrest.rpc("error_reports_enabled").decodeAs<Boolean>()

    override suspend fun send(reports: List<ErrorReport>): Int {
        val batch = json.encodeToJsonElement(ListSerializer(ErrorReport.serializer()), reports)
        return supabase.postgrest.rpc("report_client_errors", buildJsonObject { put("p_reports", batch) }).decodeAs<Int>()
    }
}

/**
 * Sends what [ErrorReporter] queued whenever there is a session and something waits, a moment after it was queued (a
 * failure rarely comes alone). [App][dev.lacruzjs.sobreio.App] runs it for as long as the UI lives.
 *
 * Its own failures are never reported, or a broken connection would report itself forever: the reports stay queued
 * and go with the next attempt (the next report, the next sign-in or the next launch). It never goes through
 * `safeCall`, which would report them.
 *
 * Before sending it asks the database whether the person objected ([ErrorReportConsent]); if so, the queue is dropped
 * unsent. The database refuses their reports anyway: this keeps them on the device too.
 */
class ErrorReportUploader(
    private val sender: ErrorReportSender,
    private val signedIn: Flow<Boolean>,
    private val consent: ErrorReportConsent = ErrorReportConsent { true },
    private val reporter: ErrorReporter = ErrorReporter,
    private val settle: Long = SETTLE_MILLIS,
) {
    constructor(supabase: SupabaseClient) : this(SupabaseErrorReportSender(supabase), supabase)

    private constructor(remote: SupabaseErrorReportSender, supabase: SupabaseClient) : this(
        sender = remote,
        signedIn = supabase.auth.sessionStatus.map { it is SessionStatus.Authenticated },
        consent = remote,
    )

    private val mutex = Mutex()

    suspend fun run() {
        combine(signedIn.distinctUntilChanged(), reporter.pending) { session, waiting -> session && waiting > 0 }
            .distinctUntilChanged()
            .collectLatest { ready ->
                if (ready) {
                    delay(settle)
                    flush()
                }
            }
    }

    /** Sends every queued report, [BATCH] at a time, until the queue is empty or a call fails. */
    suspend fun flush() = mutex.withLock {
        if (reporter.peek(1).isEmpty()) return@withLock
        val allowed = try {
            consent.enabled()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@withLock
        }
        reporter.setEnabled(allowed)
        if (!allowed) return@withLock
        while (true) {
            val batch = reporter.peek(BATCH)
            if (batch.isEmpty()) return@withLock
            try {
                sender.send(batch)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@withLock
            }
            // Stored or refused as invalid by the database (its daily cap included): either way, never sent again
            reporter.remove(batch)
        }
    }

    companion object {
        /** The most `report_client_errors` takes in one call. */
        const val BATCH = 20
        const val SETTLE_MILLIS = 3_000L
    }
}

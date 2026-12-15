package dev.lacruzjs.sobreio.data.errors

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One failure the app could not handle, as `report_client_errors` stores it (D-62). It never holds money, names, notes
 * or search text: [ErrorReportSanitizer] builds it from the exception and keeps only its type, a scrubbed message and
 * the stack frames.
 */
@Serializable
data class ErrorReport(
    @SerialName("occurred_at") val occurredAt: String,
    val kind: String,
    @SerialName("error_type") val errorType: String,
    @SerialName("error_code") val errorCode: String? = null,
    val message: String? = null,
    @SerialName("stack_trace") val stackTrace: String? = null,
    @SerialName("top_frame") val topFrame: String? = null,
    val platform: String,
    @SerialName("app_version") val appVersion: String,
    @SerialName("os_version") val osVersion: String? = null,
    @SerialName("device_model") val deviceModel: String? = null,
    val locale: String? = null,
    val screen: String? = null,
    @SerialName("group_id") val groupId: String? = null,
    val breadcrumbs: List<Breadcrumb> = emptyList(),
    @SerialName("session_id") val sessionId: String? = null,
) {
    companion object {
        /** Nothing caught it: the app closed (Android, iOS) or the page stopped (web). Sent on the next launch. */
        const val CRASH = "crash"

        /** Caught, but not one of the failures the app expects: it became [dev.lacruzjs.sobreio.domain.error.AppError.Unknown]. */
        const val UNEXPECTED = "unexpected"
    }
}

/** A screen the person went through before the failure, oldest first. The screen is the navigation key's name only. */
@Serializable
data class Breadcrumb(val at: String, val screen: String)

/** Where the app runs, sent with every report. */
data class DeviceDetails(val platform: String, val osVersion: String?, val deviceModel: String?)

/** The device's own small store for the reports waiting to be sent. Writes must be on disk when they return: a crash follows. */
interface ErrorReportStorage {
    fun read(): String?
    fun write(value: String)

    /** In memory only, for tests and as a fallback. */
    class InMemory : ErrorReportStorage {
        private var value: String? = null
        override fun read(): String? = value
        override fun write(value: String) {
            this.value = value
        }
    }
}

/** The platform's store: SharedPreferences written with commit on Android, NSUserDefaults synchronised on iOS, localStorage on the web. */
expect fun platformErrorReportStorage(): ErrorReportStorage

/** Platform, system version and device model. */
expect fun platformDeviceDetails(): DeviceDetails

/** Records any exception nothing caught as a [ErrorReport.CRASH] before the platform ends the app. */
expect fun installCrashHandler()

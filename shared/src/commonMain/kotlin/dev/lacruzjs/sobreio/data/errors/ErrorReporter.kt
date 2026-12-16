package dev.lacruzjs.sobreio.data.errors

import dev.lacruzjs.sobreio.AppConfig
import dev.lacruzjs.sobreio.domain.error.AppError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Collects the failures the app could not handle (D-62, "Error reports" in docs/architecture.md). A global object, not a
 * Koin single: [dev.lacruzjs.sobreio.data.remote.ErrorMapper] and the platforms' crash handlers call it, and a crash
 * handler runs when nothing else can be trusted.
 *
 * Reports wait in the device's own store ([ErrorReportStorage]) until [ErrorReportUploader] sends them with a session,
 * so a crash, a failure while offline or one before signing in is not lost. The queue keeps the newest [MAX_QUEUED].
 * One run reports the same bug at most [MAX_SAME_PER_RUN] times, so a failure in a loop does not flood the queue.
 */
@OptIn(ExperimentalAtomicApi::class, ExperimentalUuidApi::class)
object ErrorReporter {

    const val MAX_QUEUED = 50
    const val MAX_SAME_PER_RUN = 3
    const val MAX_BREADCRUMBS = 30

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; explicitNulls = false }
    private val serializer = ListSerializer(ErrorReport.serializer())

    private var storage: ErrorReportStorage = ErrorReportStorage.InMemory()
    private var device: DeviceDetails = DeviceDetails(platform = "android", osVersion = null, deviceModel = null)
    private var now: () -> String = { Clock.System.now().toString() }
    private var appVersion: String = AppConfig.APP_VERSION

    /** One id per launch: reports of the same run share it. */
    val sessionId: String = Uuid.random().toString()

    private val queue = AtomicReference<List<ErrorReport>>(emptyList())
    private val trail = AtomicReference<List<Breadcrumb>>(emptyList())
    private val seen = AtomicReference<Map<String, Int>>(emptyMap())
    private var groupId: String? = null
    private var locale: String? = null
    private val enabled = AtomicReference(true)

    private val _pending = MutableStateFlow(0)

    /** How many reports wait to be sent; the uploader sends when it is above zero and there is a session. */
    val pending: StateFlow<Int> = _pending.asStateFlow()

    /** Called once by `initKoin`; tests pass their own store, device and clock. Loads what an earlier run left. */
    fun install(
        storage: ErrorReportStorage,
        device: DeviceDetails,
        appVersion: String = AppConfig.APP_VERSION,
        now: () -> String = { Clock.System.now().toString() },
    ) {
        this.storage = storage
        this.device = device
        this.appVersion = appVersion
        this.now = now
        val stored = runCatching { storage.read()?.let { json.decodeFromString(serializer, it) } }.getOrNull().orEmpty()
        queue.store(stored.takeLast(MAX_QUEUED))
        trail.store(emptyList())
        seen.store(emptyMap())
        groupId = null
        enabled.store(true)
        _pending.value = queue.load().size
    }

    /** The screen now on top (its navigation key's name, never its arguments) and the group it belongs to, if any. */
    fun onScreen(screen: String, groupId: String?) {
        this.groupId = groupId
        update(trail) { (it + Breadcrumb(now(), screen)).takeLast(MAX_BREADCRUMBS) }
    }

    fun setLocale(languageTag: String) {
        locale = languageTag
    }

    /** Whether new failures are queued; true until the database says the person objected. */
    val isEnabled: Boolean get() = enabled.load()

    /**
     * The person's choice, as the database answered it (`error_reports_enabled` / `set_error_reports`). Objecting drops
     * the queue at once and queues nothing more in this run. The choice is not kept on the device: the next launch
     * queues again until [ErrorReportUploader] asks the database, which also drops what waited, so nothing of a person
     * who objected ever leaves the device.
     */
    fun setEnabled(enabled: Boolean) {
        this.enabled.store(enabled)
        if (!enabled) clear()
    }

    /** Drops every queued report. */
    fun clear() {
        persist(update(queue) { emptyList() })
    }

    /**
     * A caught failure that became [AppError.Unknown]. Expected failures (network, business rules, validation) are
     * never passed here, nor a cancelled coroutine.
     */
    fun reportUnexpected(error: Throwable) {
        if (error is CancellationException || (error is AppError && error !is AppError.Unknown)) return
        val cause = (error as? AppError.Unknown)?.cause ?: error
        enqueue(build(ErrorReport.UNEXPECTED, cause))
    }

    /** Nothing caught [error]: written to the store at once, because the app ends right after. Never throws. */
    fun recordCrash(error: Throwable) {
        runCatching { enqueue(build(ErrorReport.CRASH, error)) }
    }

    /**
     * An error that never was a Kotlin exception: the browser's `error` and `unhandledrejection` events. Its JavaScript
     * stack goes through the same cleaning as a Kotlin one.
     */
    fun recordCrash(errorType: String, message: String?, stack: String?) {
        runCatching {
            val clean = stack?.let(ErrorReportSanitizer::sanitizeStack)
            val base = build(ErrorReport.CRASH, Throwable())
            enqueue(base.copy(
                errorType = errorType.take(200).ifBlank { "Error" },
                errorCode = null,
                message = message?.let(ErrorReportSanitizer::scrub)?.takeIf { it.isNotBlank() },
                stackTrace = clean,
                topFrame = ErrorReportSanitizer.topFrame(clean),
            ))
        }
    }

    /** Up to [count] of the oldest reports, for one upload. */
    fun peek(count: Int): List<ErrorReport> = queue.load().take(count)

    /** Drops the [sent] reports once the database stored them (a report queued meanwhile stays). */
    fun remove(sent: List<ErrorReport>) {
        val left = update(queue) { current ->
            if (current.take(sent.size) == sent) current.drop(sent.size) else current.filterNot { it in sent }
        }
        persist(left)
    }

    internal fun build(kind: String, error: Throwable): ErrorReport {
        val parts = ErrorReportSanitizer.describe(error)
        val crumbs = trail.load()
        return ErrorReport(
            occurredAt = now(),
            kind = kind,
            errorType = parts.errorType,
            errorCode = parts.errorCode,
            message = parts.message,
            stackTrace = parts.stackTrace,
            topFrame = parts.topFrame,
            platform = device.platform,
            appVersion = appVersion,
            osVersion = device.osVersion,
            deviceModel = device.deviceModel,
            locale = locale,
            screen = crumbs.lastOrNull()?.screen,
            groupId = groupId,
            breadcrumbs = crumbs,
            sessionId = sessionId,
        )
    }

    private fun enqueue(report: ErrorReport) {
        if (!enabled.load()) return
        val key = listOf(report.kind, report.errorType, report.errorCode, report.topFrame).joinToString("|")
        var allowed = false
        update(seen) { counts ->
            val n = counts[key] ?: 0
            allowed = n < MAX_SAME_PER_RUN
            if (allowed) counts + (key to n + 1) else counts
        }
        if (!allowed) return
        persist(update(queue) { (it + report).takeLast(MAX_QUEUED) })
    }

    private fun persist(reports: List<ErrorReport>) {
        _pending.value = reports.size
        runCatching { storage.write(json.encodeToString(serializer, reports)) }
    }

    private inline fun <T> update(ref: AtomicReference<T>, transform: (T) -> T): T {
        while (true) {
            val current = ref.load()
            val next = transform(current)
            if (ref.compareAndSet(current, next)) return next
        }
    }
}

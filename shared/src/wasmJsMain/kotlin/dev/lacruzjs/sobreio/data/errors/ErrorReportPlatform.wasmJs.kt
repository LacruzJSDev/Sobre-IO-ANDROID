package dev.lacruzjs.sobreio.data.errors

import kotlinx.browser.localStorage
import kotlinx.browser.window

/** localStorage: synchronous, and it outlives the tab. */
actual fun platformErrorReportStorage(): ErrorReportStorage = object : ErrorReportStorage {
    override fun read(): String? = runCatching { localStorage.getItem(KEY) }.getOrNull()

    override fun write(value: String) {
        runCatching { localStorage.setItem(KEY, value) }
    }
}

/** The browser and system, from the user agent; there is no device model on the web. */
actual fun platformDeviceDetails(): DeviceDetails = DeviceDetails(
    platform = "web",
    osVersion = null,
    deviceModel = window.navigator.userAgent.take(100),
)

/**
 * The page does not close on an error: a failure in Compose or in the Wasm code reaches the window as an `error` event,
 * a rejected promise as `unhandledrejection`. Both are recorded as crashes. A coroutine's uncaught exception only goes
 * to the console here, so it is not seen.
 */
actual fun installCrashHandler() {
    addErrorListeners { type, message, stack -> ErrorReporter.recordCrash(type, message, stack) }
}

private fun addErrorListeners(onError: (String, String?, String?) -> Unit): Unit = js(
    """{
    window.addEventListener('error', (e) => {
        const err = e.error;
        onError((err && err.name) || 'Error', e.message || (err && err.message) || null, (err && err.stack) || null);
    });
    window.addEventListener('unhandledrejection', (e) => {
        const r = e.reason;
        onError((r && r.name) || 'UnhandledRejection', (r && r.message) || (r == null ? null : String(r)), (r && r.stack) || null);
    });
}"""
)

private const val KEY = "sobreio_error_reports"

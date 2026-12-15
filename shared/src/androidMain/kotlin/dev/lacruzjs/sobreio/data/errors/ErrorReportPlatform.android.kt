package dev.lacruzjs.sobreio.data.errors

import android.content.Context
import android.os.Build
import org.koin.mp.KoinPlatform

/**
 * Its own SharedPreferences file, written with `commit()`: the default `apply()` writes later, and after a crash there is
 * no later. The Context comes from Koin (`androidContext`), started before anything can fail.
 */
actual fun platformErrorReportStorage(): ErrorReportStorage = object : ErrorReportStorage {
    private val prefs by lazy {
        KoinPlatform.getKoin().get<Context>().getSharedPreferences(FILE, Context.MODE_PRIVATE)
    }

    override fun read(): String? = prefs.getString(KEY, null)

    override fun write(value: String) {
        prefs.edit().putString(KEY, value).commit()
    }
}

actual fun platformDeviceDetails(): DeviceDetails = DeviceDetails(
    platform = "android",
    osVersion = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
    deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
)

/** Records the crash, then hands it to the handler that was there (the system's, which closes the app). */
actual fun installCrashHandler() {
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    if (previous is CrashRecorder) return
    Thread.setDefaultUncaughtExceptionHandler(CrashRecorder(previous))
}

private class CrashRecorder(private val next: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
    override fun uncaughtException(thread: Thread, error: Throwable) {
        ErrorReporter.recordCrash(error)
        next?.uncaughtException(thread, error)
    }
}

private const val FILE = "sobreio_error_reports"
private const val KEY = "queue"

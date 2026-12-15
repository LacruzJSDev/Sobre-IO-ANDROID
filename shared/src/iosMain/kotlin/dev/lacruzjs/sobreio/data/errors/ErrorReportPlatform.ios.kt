package dev.lacruzjs.sobreio.data.errors

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIDevice
import platform.posix.uname
import platform.posix.utsname
import kotlin.experimental.ExperimentalNativeApi

/** NSUserDefaults, synchronised on every write: after a crash the process is gone before it would save on its own. */
actual fun platformErrorReportStorage(): ErrorReportStorage = object : ErrorReportStorage {
    override fun read(): String? = NSUserDefaults.standardUserDefaults.stringForKey(KEY)

    override fun write(value: String) {
        NSUserDefaults.standardUserDefaults.setObject(value, forKey = KEY)
        NSUserDefaults.standardUserDefaults.synchronize()
    }
}

/** The model identifier ("iPhone17,1"), not UIDevice's "iPhone": it tells the devices apart. */
@OptIn(ExperimentalForeignApi::class)
actual fun platformDeviceDetails(): DeviceDetails {
    val machine = runCatching {
        memScoped {
            val info = alloc<utsname>()
            uname(info.ptr)
            info.machine.toKString()
        }
    }.getOrNull()
    return DeviceDetails(
        platform = "ios",
        osVersion = UIDevice.currentDevice.systemVersion,
        deviceModel = machine ?: UIDevice.currentDevice.model,
    )
}

/**
 * Kotlin/Native calls this hook for an exception nothing caught (a Compose callback, a coroutine) and ends the app when it
 * returns. A crash in Swift or Objective-C code does not come through here.
 */
@OptIn(ExperimentalNativeApi::class)
actual fun installCrashHandler() {
    var previous: ReportUnhandledExceptionHook? = null
    previous = setUnhandledExceptionHook { error ->
        ErrorReporter.recordCrash(error)
        previous?.invoke(error)
    }
}

private const val KEY = "sobreio_error_reports"

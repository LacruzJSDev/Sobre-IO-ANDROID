package dev.lacruzjs.sobreio

import android.app.Application
import android.os.Build
import dev.lacruzjs.sobreio.di.initKoin
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.logger.Level

class SobreioApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // The device picks the Supabase project, not the build type: an emulator talks to the local stack (DEV_… keys),
        // a real phone or tablet to the hosted project (PROD_… keys), a debug build from Android Studio included
        initKoin(debugBuild = BuildConfig.DEBUG, production = !isEmulator()) {
            androidLogger(if (BuildConfig.DEBUG) Level.INFO else Level.NONE)
            androidContext(this@SobreioApplication)
        }
    }
}

/** The Android emulator (goldfish or ranchu hardware, the SDK's generic images), as opposed to a real device. */
private fun isEmulator(): Boolean =
    Build.HARDWARE in setOf("goldfish", "ranchu") ||
        Build.FINGERPRINT.startsWith("generic") ||
        Build.FINGERPRINT.contains("emulator") ||
        Build.PRODUCT.startsWith("sdk") ||
        Build.PRODUCT.contains("emulator")


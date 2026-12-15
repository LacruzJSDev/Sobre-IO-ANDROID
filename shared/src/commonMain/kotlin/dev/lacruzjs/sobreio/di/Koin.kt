package dev.lacruzjs.sobreio.di

import dev.lacruzjs.sobreio.AppConfig
import dev.lacruzjs.sobreio.data.debug.RequestLog
import dev.lacruzjs.sobreio.data.errors.ErrorReporter
import dev.lacruzjs.sobreio.data.errors.installCrashHandler
import dev.lacruzjs.sobreio.data.errors.platformDeviceDetails
import dev.lacruzjs.sobreio.data.errors.platformErrorReportStorage
import dev.lacruzjs.sobreio.data.debug.RequestObserver
import dev.lacruzjs.sobreio.data.remote.SupabaseConnection
import org.koin.core.context.startKoin
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module

/**
 * Starts Koin with every module of the app; each platform adds its own pieces (Android context, logger) in [config].
 * [debugBuild] turns on the request log (`[sobreio.req]` lines: every request to Supabase and a summary per screen); a
 * release build passes false. [production] picks the Supabase project: `AppConfig.DEVELOPMENT` (the local stack) on the
 * Android emulator, the iOS simulator and the web app served from this machine; `AppConfig.PRODUCTION` on a real phone or
 * tablet, whatever the build type, and in the published web app. Each platform decides it from where it runs, never from a
 * setting the user can change (docs/architecture.md, "Configuration").
 */
fun initKoin(debugBuild: Boolean = false, production: Boolean = false, config: KoinAppDeclaration = {}) {
    val connection = if (production) AppConfig.PRODUCTION else AppConfig.DEVELOPMENT
    startKoin {
        config()
        modules(
            appModules + module {
                single<RequestObserver> { if (debugBuild) RequestLog() else RequestObserver.None }
                single<SupabaseConnection> { connection }
            },
        )
    }
    // After Koin: the Android store reads its Context from it. From here on a crash is kept for the next launch (D-62)
    ErrorReporter.install(platformErrorReportStorage(), platformDeviceDetails())
    installCrashHandler()
}

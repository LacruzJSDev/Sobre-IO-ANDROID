package dev.lacruzjs.sobreio.di

import dev.lacruzjs.sobreio.AppConfig
import dev.lacruzjs.sobreio.data.debug.RequestLog
import dev.lacruzjs.sobreio.data.debug.RequestObserver
import dev.lacruzjs.sobreio.data.remote.SupabaseConnection
import org.koin.core.context.startKoin
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module

/**
 * Starts Koin with every module of the app; each platform adds its own pieces (Android context, logger) in [config].
 * [debugBuild] turns on the request log (`[sobreio.req]` lines: every request to Supabase and a summary per screen); a
 * release build passes false. [production] picks the Supabase project: `AppConfig.PRODUCTION` for a release build (Android
 * `release`, Xcode Release, the published web app), `AppConfig.DEVELOPMENT` (the local stack) for the rest; each platform
 * decides it from its build type, never from a setting the user can change (docs/architecture.md, "Configuration").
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
}

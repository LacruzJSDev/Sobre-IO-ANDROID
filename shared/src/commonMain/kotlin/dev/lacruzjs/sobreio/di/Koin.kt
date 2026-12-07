package dev.lacruzjs.sobreio.di

import dev.lacruzjs.sobreio.data.debug.RequestLog
import dev.lacruzjs.sobreio.data.debug.RequestObserver
import org.koin.core.context.startKoin
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module

/**
 * Starts Koin with every module of the app; each platform adds its own pieces (Android context, logger) in [config].
 * [debugBuild] turns on the request log (`[sobreio.req]` lines: every request to Supabase and a summary per screen); a
 * release build passes false.
 */
fun initKoin(debugBuild: Boolean = false, config: KoinAppDeclaration = {}) {
    startKoin {
        config()
        modules(appModules + module { single<RequestObserver> { if (debugBuild) RequestLog() else RequestObserver.None } })
    }
}

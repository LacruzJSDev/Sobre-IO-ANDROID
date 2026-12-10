package dev.lacruzjs.sobreio.data.remote

/**
 * One Supabase project the app can talk to, as `AppConfig` carries it: `AppConfig.DEVELOPMENT` (the local stack) or
 * `AppConfig.PRODUCTION` (the hosted project). `initKoin` provides the one of this build (docs/architecture.md,
 * "Configuration"). [urlIos] is the same stack as [url] seen from the iOS simulator or a browser on the Mac (127.0.0.1
 * instead of the emulator's 10.0.2.2), or from an iPhone on the LAN; a hosted project has the same URL on both.
 * [googleWebClientId] is blank where Google sign-in is hidden.
 */
data class SupabaseConnection(
    val url: String,
    val urlIos: String,
    val publishableKey: String,
    val googleWebClientId: String,
)

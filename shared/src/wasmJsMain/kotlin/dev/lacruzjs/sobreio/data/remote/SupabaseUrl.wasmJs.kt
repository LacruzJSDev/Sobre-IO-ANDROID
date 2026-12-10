package dev.lacruzjs.sobreio.data.remote

/** A browser on the Mac sees the local stack at 127.0.0.1, like the iOS simulator; a hosted project is the same URL. */
internal actual fun platformSupabaseUrl(connection: SupabaseConnection): String = connection.urlIos

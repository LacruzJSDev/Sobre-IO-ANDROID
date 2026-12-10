package dev.lacruzjs.sobreio.di

import dev.lacruzjs.sobreio.ui.auth.google.IosGoogleSignInProvider
import dev.lacruzjs.sobreio.ui.auth.google.IosGoogleSignInRegistry
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform
import platform.Foundation.NSProcessInfo

/**
 * Entry point for Swift (`IosKoinKt.setUpKoin(googleSignIn:)`), called once when the iOS app starts. Not named
 * `initKoin`: Kotlin/Native would export a function starting with `init` as `doInitKoin`.
 *
 * [googleSignIn] is the Swift implementation on top of the GoogleSignIn SDK; with null the Google button stays hidden.
 */
@OptIn(ExperimentalNativeApi::class)
fun setUpKoin(googleSignIn: IosGoogleSignInProvider?) {
    IosGoogleSignInRegistry.provider = googleSignIn
    // The device picks the Supabase project, not the configuration: the simulator talks to the local stack (DEV_… keys),
    // an iPhone or iPad to the hosted project (PROD_… keys), a Debug run from Xcode included. Debug only adds the request log
    initKoin(debugBuild = Platform.isDebugBinary, production = !isSimulator())
}

/** The iOS simulator sets SIMULATOR_DEVICE_NAME in the environment of every app it runs; a real device never does. */
private fun isSimulator(): Boolean = NSProcessInfo.processInfo.environment["SIMULATOR_DEVICE_NAME"] != null


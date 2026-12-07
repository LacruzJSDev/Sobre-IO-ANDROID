package dev.lacruzjs.sobreio.di

import dev.lacruzjs.sobreio.ui.auth.google.IosGoogleSignInProvider
import dev.lacruzjs.sobreio.ui.auth.google.IosGoogleSignInRegistry
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform

/**
 * Entry point for Swift (`IosKoinKt.setUpKoin(googleSignIn:)`), called once when the iOS app starts. Not named
 * `initKoin`: Kotlin/Native would export a function starting with `init` as `doInitKoin`.
 *
 * [googleSignIn] is the Swift implementation on top of the GoogleSignIn SDK; with null the Google button stays hidden.
 */
@OptIn(ExperimentalNativeApi::class)
fun setUpKoin(googleSignIn: IosGoogleSignInProvider?) {
    IosGoogleSignInRegistry.provider = googleSignIn
    // A Debug build of the Xcode project links a debug framework: the request log is on there
    initKoin(debugBuild = Platform.isDebugBinary)
}

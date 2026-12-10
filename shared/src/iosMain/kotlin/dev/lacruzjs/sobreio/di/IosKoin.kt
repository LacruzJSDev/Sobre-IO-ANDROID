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
    // embedAndSignAppleFrameworkForXcode links a debug framework for the Debug configuration of the Xcode project and a
    // release one for Release: Debug has the request log and the local stack, Release the hosted project
    initKoin(debugBuild = Platform.isDebugBinary, production = !Platform.isDebugBinary)
}

package dev.lacruzjs.sobreio.ui.install

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

@Composable
actual fun rememberInstallApp(): InstallApp? {
    var dismissed by remember { mutableStateOf(isInstallDismissed()) }
    var kind by remember { mutableStateOf(currentInstallKind()) }
    // Chrome fires beforeinstallprompt some time after the page loads (pwa.js keeps the event): look again until it does
    LaunchedEffect(dismissed) {
        while (!dismissed && kind == null) {
            delay(1000)
            kind = currentInstallKind()
        }
    }
    val current = kind
    if (dismissed || current == null) return null
    return InstallApp(
        kind = current,
        install = { promptInstall(); kind = null },
        dismiss = { rememberInstallDismissed(); dismissed = true },
    )
}

private fun currentInstallKind(): InstallKind? = when {
    isStandalone() -> null
    isNativeInstallReady() -> InstallKind.Native
    isIosBrowser() -> InstallKind.IosInstructions
    else -> null
}

/** True when the app already runs from the home screen (or as an installed desktop app). */
private fun isStandalone(): Boolean = js(
    "window.matchMedia('(display-mode: standalone)').matches || window.navigator.standalone === true"
)

/** Safari on iPhone and iPad (iPadOS reports itself as a Mac with a touch screen). */
private fun isIosBrowser(): Boolean = js(
    "/iPad|iPhone|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1)"
)

private fun isNativeInstallReady(): Boolean = js("!!(window.sobreioPwa && window.sobreioPwa.deferred)")

private fun promptInstall(): Unit = js("{ if (window.sobreioPwa) window.sobreioPwa.install(); }")

private fun isInstallDismissed(): Boolean = js(
    "(() => { try { return localStorage.getItem('sobreio.install.dismissed') === '1'; } catch (e) { return false; } })()"
)

private fun rememberInstallDismissed(): Unit = js(
    "{ try { localStorage.setItem('sobreio.install.dismissed', '1'); } catch (e) {} }"
)

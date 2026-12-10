package dev.lacruzjs.sobreio

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import dev.lacruzjs.sobreio.di.initKoin
import kotlinx.browser.document
import kotlinx.browser.window

/** Loads the IANA time zone database into kotlinx-datetime, so `TimeZone.of(group.timezone)` works in the browser. */
@JsModule("@js-joda/timezone")
external object JsJodaTimeZoneModule

private val timeZones = JsJodaTimeZoneModule

/**
 * True in the bundle of `wasmJsBrowserDistribution` (webpack's production mode), false under `wasmJsBrowserDevelopmentRun`:
 * webpack.config.d/sobreio-environment.js defines SOBREIO_PRODUCTION in both. Without it (no webpack) it is false.
 */
private fun isProductionBundle(): Boolean = js("typeof SOBREIO_PRODUCTION !== 'undefined' && SOBREIO_PRODUCTION === true")

/** The web app: the same [App] as on the phone, drawn into the page body (`index.html`). */
@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    timeZones
    // Served from this Mac (the development server or a local copy of the build): the request log goes to the console
    // The production bundle talks to the hosted project, the development server to the local stack
    initKoin(debugBuild = window.location.hostname in setOf("localhost", "127.0.0.1"), production = isProductionBundle())
    ComposeViewport(document.body!!) { App() }
}

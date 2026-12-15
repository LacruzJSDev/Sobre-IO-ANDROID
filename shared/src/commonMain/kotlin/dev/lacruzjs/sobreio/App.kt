package dev.lacruzjs.sobreio

import dev.lacruzjs.sobreio.ui.components.charts.ChartZoomHost
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.intl.Locale
import dev.lacruzjs.sobreio.data.errors.ErrorReportUploader
import dev.lacruzjs.sobreio.data.errors.ErrorReporter
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.lacruzjs.sobreio.data.local.AppPreferencesStore
import dev.lacruzjs.sobreio.navigation.NavigationWrapper
import dev.lacruzjs.sobreio.ui.components.OutsidePressHostProvider
import dev.lacruzjs.sobreio.ui.theme.SobreioTheme
import org.koin.compose.koinInject

/** Root of the UI, shared by every platform. Each platform hosts it (an Activity, a UIViewController). */
@Composable
fun App() {
    val preferences = koinInject<AppPreferencesStore>()
    val colorBlindSafe by preferences.colorBlindSafe.collectAsStateWithLifecycle()
    // Error reports (D-62): sent while the UI lives, tagged with the language the app shows
    val uploader = koinInject<ErrorReportUploader>()
    LaunchedEffect(uploader) { uploader.run() }
    val languageTag = Locale.current.toLanguageTag()
    LaunchedEffect(languageTag) { ErrorReporter.setLocale(languageTag) }
    SobreioTheme(colorBlindSafe = colorBlindSafe) {
        // An open swipe row closes when anything outside it is touched, anywhere in the app
        OutsidePressHostProvider { ChartZoomHost { NavigationWrapper() } }
    }
}

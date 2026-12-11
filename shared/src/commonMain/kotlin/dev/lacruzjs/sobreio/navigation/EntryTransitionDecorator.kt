package dev.lacruzjs.sobreio.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import dev.lacruzjs.sobreio.ui.components.LocalEntryTransition

/**
 * Hands every entry the enter / exit transition of the scene that shows it as [LocalEntryTransition], which screens read
 * through `isEntryLeaving` and `FocusOnArrival` (`ui/components/EntryTransition.kt`). NavDisplay's own
 * `LocalNavAnimatedContentScope` throws outside a NavDisplay, so screens never read it directly: previews and tests get
 * null, "shown and settled".
 */
@Composable
fun <T : Any> rememberEntryTransitionDecorator(): NavEntryDecorator<T> = remember {
    NavEntryDecorator { entry ->
        CompositionLocalProvider(LocalEntryTransition provides LocalNavAnimatedContentScope.current.transition) {
            entry.Content()
        }
    }
}

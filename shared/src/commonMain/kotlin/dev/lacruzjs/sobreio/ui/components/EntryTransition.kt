package dev.lacruzjs.sobreio.ui.components

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Transition
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.flow.first

/**
 * The enter / exit transition of the navigation entry this content belongs to: the transition of the scene that shows it,
 * provided by the navigation (`rememberEntryTransitionDecorator`). Null outside a NavDisplay (previews, tests), where a
 * screen counts as shown and never leaving.
 */
val LocalEntryTransition = staticCompositionLocalOf<Transition<EnterExitState>?> { null }

/**
 * Whether this screen has started to leave: its exit transition is running, by any path (Save, the X, system back, the
 * iOS edge swipe or Android's predictive back while the finger is down). A cancelled gesture makes it false again.
 */
@Composable
fun isEntryLeaving(): Boolean = LocalEntryTransition.current?.targetState == EnterExitState.PostExit

/**
 * Gives [focusRequester] the focus once the screen has finished arriving, never while it slides in. Asking at once makes
 * the keyboard open for a field that is still moving: on iPadOS the small floating keypad then points at where the field
 * was mid-slide (the right edge) and covers the form. Inside the list-detail scene, or when nothing animates, the screen
 * is already settled and the focus is given at once.
 */
@Composable
fun FocusOnArrival(focusRequester: FocusRequester, enabled: Boolean = true) {
    val transition = LocalEntryTransition.current
    LaunchedEffect(focusRequester, enabled) {
        if (!enabled) return@LaunchedEffect
        if (transition != null) {
            snapshotFlow {
                transition.currentState == EnterExitState.Visible && transition.targetState == EnterExitState.Visible
            }.first { it }
        }
        // The field may have left the composition meanwhile (the form changed state): nothing to focus then
        runCatching { focusRequester.requestFocus() }
    }
}

/**
 * The keyboard side of a screen with fields, for its leaving: the moment the screen starts to leave ([isEntryLeaving]) the
 * keyboard closes, so it goes down first instead of after the slide (iOS only dismissed it when the field left the
 * composition, at the end of the exit). Returns whether the screen is leaving, for [imePaddingUnlessLeaving].
 */
@Composable
fun rememberKeyboardClosedOnLeave(): Boolean {
    val leaving = isEntryLeaving()
    val dismissKeyboard = rememberDismissKeyboard()
    LaunchedEffect(leaving) { if (leaving) dismissKeyboard() }
    return leaving
}

/**
 * [imePadding] while the screen is shown; once it is [leaving], the padding it had at that moment, fixed. The keyboard
 * goes down while the screen slides away, and following it would lay the form out again on every frame of the slide
 * (the stutter seen on iOS). The fixed padding also consumes the insets it stands for, so the paddings inside (the
 * navigation bar) do not jump either.
 */
@Composable
fun Modifier.imePaddingUnlessLeaving(leaving: Boolean): Modifier {
    if (!leaving) return imePadding()
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val frozen = remember {
        // Read once, without subscribing this composition to every frame of the keyboard's animation
        Snapshot.withoutReadObservation { with(density) { ime.getBottom(density).toDp() } }
    }
    return padding(bottom = frozen).consumeWindowInsets(PaddingValues(bottom = frozen))
}

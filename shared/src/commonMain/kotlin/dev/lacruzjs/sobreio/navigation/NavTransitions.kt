package dev.lacruzjs.sobreio.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.unveilIn
import androidx.compose.animation.veilOut
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.navigation3.scene.Scene
import androidx.navigationevent.NavigationEvent

/**
 * How one screen replaces another, the same on Android, iOS and the web (decided 2026-12; the library's defaults differ:
 * a 700 ms cross-fade on Android, a slide on iOS, nothing in the browser). Forward, the new screen comes in from the end
 * side (the right in a left-to-right language) over the old one, which drifts a quarter of the way to the start under a
 * veil; back is the same played in reverse, so the screen that leaves goes back to the end side. The back gesture (the
 * iOS edge swipe, Android's predictive back) drives the back animation with the finger.
 *
 * Panes inside the list-detail scene never animate ([AdaptiveListDetail]): these specs only run when the scene changes.
 */
internal object NavTransitions {
    /** Long enough to follow the page, short enough not to wait for it: the iOS push. */
    private const val DurationMillis = 500

    /** The iOS navigation curve: quick start, long soft landing. */
    private val Easing: Easing = CubicBezierEasing(0.2833f, 0.99f, 0.31833f, 0.99f)

    private fun spec(easing: Easing = Easing): FiniteAnimationSpec<IntOffset> = tween(DurationMillis, easing = easing)

    private fun veil(easing: Easing = Easing): FiniteAnimationSpec<Color> = tween(DurationMillis, easing = easing)

    /** A new screen on top: in from the end side, the old one drifts to the start under a veil. */
    @OptIn(ExperimentalAnimationApi::class)
    fun <T : Any> push(): AnimatedContentTransitionScope<Scene<T>>.() -> ContentTransform = {
        ContentTransform(
            targetContentEnter = slideIntoContainer(SlideDirection.Start, spec()),
            initialContentExit = slideOutOfContainer(SlideDirection.Start, spec(), targetOffset = { it / 4 }) +
                veilOut(veil()),
        )
    }

    /** Back: the screen on top leaves to the end side and uncovers the one under it. */
    @OptIn(ExperimentalAnimationApi::class)
    fun <T : Any> pop(): AnimatedContentTransitionScope<Scene<T>>.() -> ContentTransform = {
        ContentTransform(
            targetContentEnter = slideIntoContainer(SlideDirection.End, spec(), initialOffset = { it / 4 }) +
                unveilIn(veil()),
            initialContentExit = slideOutOfContainer(SlideDirection.End, spec()),
        )
    }

    /**
     * Back driven by a gesture: [pop] with a linear curve, since the finger's progress seeks it (NavDisplay finishes or
     * reverses it with the time left when the finger lifts). The page follows the finger: away from the edge the swipe
     * started at (the left edge on iOS and the usual case on Android, so it leaves to the right like [pop]).
     */
    @OptIn(ExperimentalAnimationApi::class)
    fun <T : Any> predictivePop(): AnimatedContentTransitionScope<Scene<T>>.(Int) -> ContentTransform = { edge ->
        val towards = if (edge == NavigationEvent.EDGE_RIGHT) SlideDirection.Left else SlideDirection.Right
        ContentTransform(
            targetContentEnter = slideIntoContainer(towards, spec(LinearEasing), initialOffset = { it / 4 }) +
                unveilIn(veil(LinearEasing)),
            initialContentExit = slideOutOfContainer(towards, spec(LinearEasing)),
        )
    }
}

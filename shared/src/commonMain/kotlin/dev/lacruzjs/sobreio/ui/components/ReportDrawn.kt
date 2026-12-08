package dev.lacruzjs.sobreio.ui.components

import androidx.compose.runtime.Composable

/**
 * Tells the platform that the first screen a user waits for is complete once [predicate] is true (plan de rendimiento,
 * phase 4.1): on Android it is `Activity.reportFullyDrawn`, the "time to full display" that Android vitals and the startup
 * benchmark (`:baselineprofile`) measure; elsewhere it does nothing. Placed where a launch can end: the Group tab with its
 * figures, the list of groups, sign-in.
 */
@Composable
expect fun ReportDrawnWhen(predicate: () -> Boolean)

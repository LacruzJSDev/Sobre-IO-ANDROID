package dev.lacruzjs.sobreio.ui.components

import androidx.compose.runtime.Composable

/** No equivalent of Android's fully-drawn report here. */
@Composable
actual fun ReportDrawnWhen(predicate: () -> Boolean) = Unit

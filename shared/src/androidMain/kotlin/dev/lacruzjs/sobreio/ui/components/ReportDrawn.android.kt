package dev.lacruzjs.sobreio.ui.components

import androidx.compose.runtime.Composable

@Composable
actual fun ReportDrawnWhen(predicate: () -> Boolean) = androidx.activity.compose.ReportDrawnWhen(predicate)

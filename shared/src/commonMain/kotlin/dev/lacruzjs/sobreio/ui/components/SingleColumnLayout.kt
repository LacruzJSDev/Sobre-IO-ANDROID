package dev.lacruzjs.sobreio.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * A screen is never split into columns (decided 2026-12-09): on a tablet two WHOLE screens sit side by side (the list and
 * its detail, see `AdaptiveListDetail`), and each one is its phone version, held to [ContentWidth.List] and centred.
 */

/** Horizontal gutter of a screen's content. */
val PageGutter: Dp = 16.dp

/** Content padding of a screen's column or list. */
val SingleColumnPadding = PaddingValues(horizontal = PageGutter, vertical = 8.dp)

/**
 * A screen of plain sections: one scrolling column held to [ContentWidth.List] and centred. [top] goes above the sections,
 * inside the scroll (an error line).
 */
@Composable
fun SingleColumnLayout(
    modifier: Modifier = Modifier,
    spacing: Dp = 16.dp,
    top: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).contentMaxWidth(ContentWidth.List)
            .padding(SingleColumnPadding),
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        top?.invoke(this)
        content()
    }
}

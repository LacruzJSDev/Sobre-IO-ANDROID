package dev.lacruzjs.sobreio.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.ic_sobreio_mark
import org.jetbrains.compose.resources.painterResource

/**
 * Layout shared by the sign-in family of screens: brand mark, title and a form column.
 * The column is capped and centered so tablets and foldables don't get a stretched form.
 * The column rises above the keyboard ([imePaddingUnlessLeaving], then the rest of the safe-drawing insets), so the focused
 * field stays visible.
 */
@Composable
fun AuthScaffold(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Leaving for another screen of the family closes the keyboard first, like a form (see FormScaffold)
    val leaving = rememberKeyboardClosedOnLeave()
    Surface(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clearFocusOnTap()
                .imePaddingUnlessLeaving(leaving)
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_sobreio_mark),
                    contentDescription = null,
                    modifier = Modifier.size(72.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                )
                content()
            }
        }
    }
}

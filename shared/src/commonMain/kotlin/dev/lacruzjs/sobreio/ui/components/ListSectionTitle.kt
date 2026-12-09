package dev.lacruzjs.sobreio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Whether a [SectionTitle] draws its black rule. True on tabs, details and zoomed pages; `FormScaffold` and
 * `FlatBottomSheet` turn it off for what they hold, so forms and sheets keep their quiet muted titles.
 */
val LocalSectionRule = compositionLocalOf { true }

/**
 * The one title of a section, shared by [ListSectionTitle] and `FormSection`: a 2 dp rule in `onBackground` (the hero card's black; white in the dark theme, where the card itself is a dark grey) over the title in ink, 16 sp semibold. Where [LocalSectionRule] is false (forms, sheets) or
 * [ruled] says so (a day of a list is not a section) there is no rule and the title is muted in [plainStyle]. [action] sits
 * at the right of the title.
 */
@Composable
fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    ruled: Boolean = LocalSectionRule.current,
    plainStyle: TextStyle = MaterialTheme.typography.titleSmall,
    action: (@Composable () -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (ruled) {
            Box(Modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.onBackground))
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = if (ruled) 8.dp else 0.dp)) {
            Text(
                text = text,
                style = if (ruled) {
                    MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                } else {
                    plainStyle
                },
                color = if (ruled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(start = 4.dp, bottom = 2.dp),
            )
            action?.invoke()
        }
    }
}

/**
 * The title that splits a list into sections (In envelopes / Outside, Monthly spending / Bills…). Lists use it so every
 * section looks the same. A [ruled] = false title (a day of the Movements list) is the small muted one without a rule.
 */
@Composable
fun ListSectionTitle(text: String, modifier: Modifier = Modifier, ruled: Boolean = LocalSectionRule.current) {
    SectionTitle(
        text = text,
        ruled = ruled,
        plainStyle = MaterialTheme.typography.labelLarge,
        modifier = modifier.padding(top = 16.dp, bottom = 4.dp),
    )
}

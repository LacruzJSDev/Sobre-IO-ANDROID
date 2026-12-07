package dev.lacruzjs.sobreio.ui.components

import dev.lacruzjs.sobreio.ui.theme.onHeroContainer
import dev.lacruzjs.sobreio.ui.theme.HeroLabelAlpha
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.action_what_is_this
import dev.lacruzjs.sobreio.generated.resources.info_more_in_help
import dev.lacruzjs.sobreio.ui.help.LocalHelpLinks
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The small ⓘ next to a figure whose meaning is not obvious (really free, free to distribute…): a tap opens a short sheet
 * that says what the figure is and where it comes from. [paragraphs] are string resources, so every text is bilingual.
 */
@Composable
fun InfoButton(
    title: String,
    paragraphs: List<StringResource>,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    /** The help question this figure is about (its anchor on the FAQ page); adds "More in the help" when the help is known. */
    helpAnchor: String? = null,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val label = stringResource(Res.string.action_what_is_this, title)
    LabelTooltip(label, modifier = modifier) {
        IconButton(onClick = { open = true }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Outlined.Info, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
        }
    }
    if (open) {
        FlatBottomSheet(title = title, onDismiss = { open = false }) {
            paragraphs.forEach {
                Text(
                    text = stringResource(it),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            val helpUrl = helpAnchor?.let { LocalHelpLinks.current.faqUrl(Locale.current.toLanguageTag(), it) }
            if (helpUrl != null) {
                TextButton(onClick = { uriHandler.openUri(helpUrl) }, modifier = Modifier.align(Alignment.Start)) {
                    Text(stringResource(Res.string.info_more_in_help))
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.padding(start = 6.dp).size(16.dp),
                    )
                }
            }
        }
    }
}

/** A hero card label with its ⓘ right after it, in the card's own colours. */
@Composable
fun HeroLabelWithInfo(
    text: String,
    infoTitle: String,
    paragraphs: List<StringResource>,
    modifier: Modifier = Modifier,
    helpAnchor: String? = null,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        HeroLabel(text)
        InfoButton(
            title = infoTitle,
            paragraphs = paragraphs,
            tint = MaterialTheme.colorScheme.onHeroContainer.copy(alpha = HeroLabelAlpha),
            helpAnchor = helpAnchor,
        )
    }
}

package dev.lacruzjs.sobreio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.hero_below_zero
import dev.lacruzjs.sobreio.ui.theme.HeroLabelAlpha
import dev.lacruzjs.sobreio.ui.theme.LocalHeroColors
import dev.lacruzjs.sobreio.ui.theme.MoneyRole
import dev.lacruzjs.sobreio.ui.theme.heroContainer
import dev.lacruzjs.sobreio.ui.theme.onHeroContainer
import dev.lacruzjs.sobreio.ui.theme.showsBelowZeroChip
import org.jetbrains.compose.resources.stringResource

/** Height of every hero card, so the four tabs match: a label, the big figure and one footer line, nothing else. */
val HeroCardHeight = 124.dp

/**
 * The card that holds the main figure of a tab (Group: free at the end of the period; Accounts: the total in accounts;
 * Envelopes: still to distribute; Movements: the period's net): the dark `heroContainer` with `onHeroContainer` text,
 * [HeroCardHeight] high, `SobreioShapes.large` corners, no border, ring or shadow. It has three lines, spread from top
 * to bottom: the label (its context at the right), the big figure and ONE footer line. No chart or rows inside: whatever
 * explains the figure opens when the card is tapped. Use [HeroLabel] for labels (and the footer), [HeroFigure] for the
 * big figure.
 */
@Composable
fun HeroCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(HeroCardHeight)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.heroContainer)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        content = content,
    )
}

/** A label on a hero card: the card's text colour at 85 % alpha (60 % for a muted caption, through [alpha]). */
@Composable
fun HeroLabel(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.labelMedium,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    alpha: Float = HeroLabelAlpha,
) {
    Text(
        text = text,
        style = style,
        maxLines = maxLines,
        overflow = overflow,
        color = MaterialTheme.colorScheme.onHeroContainer.copy(alpha = alpha),
        modifier = modifier,
    )
}

/**
 * The big figure of a hero card. It is always `onHeroContainer` (a [MoneyRole.Plain] figure, so the colour logic stays
 * in `moneyColorFor`); when it is negative a small "Below zero" chip, light with the negative colour, sits next to it
 * (or under it when there is no room). Any other figure on the card is a plain `MoneyText` with `ink = onHeroContainer`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HeroFigure(
    amountCents: Long,
    currencyCode: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.displaySmall,
) {
    val colors = LocalHeroColors.current
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        MoneyText(
            amountCents = amountCents,
            currencyCode = currencyCode,
            role = MoneyRole.Plain,
            style = style,
            maxLines = 1,
            ink = colors.onContainer,
        )
        if (showsBelowZeroChip(amountCents)) {
            Text(
                text = stringResource(Res.string.hero_below_zero),
                style = MaterialTheme.typography.labelMedium,
                color = colors.chipContent,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(colors.chipContainer)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
    }
}

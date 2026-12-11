package dev.lacruzjs.sobreio.ui.components

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction

/**
 * The keyboard of a money amount ([AmountField], [LargeAmountField]), decided per platform in this one place: the numeric
 * keypad with a decimal separator on phones and in the browser; on an iPad the docked numbers-and-punctuation keyboard,
 * because since iPadOS 26 the system may show the decimal pad as a small floating panel that covers the form and points
 * at where the field was. No word suggestions (`autoCorrectEnabled = false`): the iPad keyboard would offer words over a
 * figure. The field's input filter ([amountCharacters]) keeps whatever keyboard it is to a figure.
 */
internal expect fun amountKeyboardOptions(imeAction: ImeAction): KeyboardOptions

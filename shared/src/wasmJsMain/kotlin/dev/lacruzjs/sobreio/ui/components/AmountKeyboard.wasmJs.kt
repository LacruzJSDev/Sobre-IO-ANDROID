package dev.lacruzjs.sobreio.ui.components

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType

internal actual fun amountKeyboardOptions(imeAction: ImeAction): KeyboardOptions =
    KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = imeAction, autoCorrectEnabled = false)

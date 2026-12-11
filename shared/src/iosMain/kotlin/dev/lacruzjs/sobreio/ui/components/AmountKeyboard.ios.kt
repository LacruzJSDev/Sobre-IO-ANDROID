package dev.lacruzjs.sobreio.ui.components

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PlatformImeOptions
import platform.UIKit.UIDevice
import platform.UIKit.UIKeyboardTypeNumbersAndPunctuation
import platform.UIKit.UIUserInterfaceIdiomPad

/** iPhone: the decimal pad. iPad: the docked numbers-and-punctuation keyboard (Compose reads the platform type first). */
@OptIn(ExperimentalComposeUiApi::class)
internal actual fun amountKeyboardOptions(imeAction: ImeAction): KeyboardOptions =
    if (UIDevice.currentDevice.userInterfaceIdiom == UIUserInterfaceIdiomPad) {
        KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = imeAction,
            autoCorrectEnabled = false,
            platformImeOptions = PlatformImeOptions { keyboardType(UIKeyboardTypeNumbersAndPunctuation) },
        )
    } else {
        KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = imeAction, autoCorrectEnabled = false)
    }

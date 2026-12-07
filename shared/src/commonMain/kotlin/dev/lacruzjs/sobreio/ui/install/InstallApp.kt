package dev.lacruzjs.sobreio.ui.install

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.lacruzjs.sobreio.generated.resources.Res
import dev.lacruzjs.sobreio.generated.resources.install_action
import dev.lacruzjs.sobreio.generated.resources.install_body
import dev.lacruzjs.sobreio.generated.resources.install_ios_body
import dev.lacruzjs.sobreio.generated.resources.install_ios_got_it
import dev.lacruzjs.sobreio.generated.resources.install_not_now
import dev.lacruzjs.sobreio.generated.resources.install_title
import dev.lacruzjs.sobreio.ui.components.InlineNotice
import org.jetbrains.compose.resources.stringResource

/** How the browser lets the user put the web app on the home screen. */
enum class InstallKind {
    /** The browser offers a prompt (Chrome and Edge): [InstallApp.install] opens it. */
    Native,

    /** Safari on iPhone and iPad has no API: the user must use Share, Add to Home Screen. */
    IosInstructions,
}

/** An offer to install the web app; [dismiss] hides it for good on this device. */
class InstallApp(val kind: InstallKind, val install: () -> Unit, val dismiss: () -> Unit)

/**
 * The offer to install the web app, or null when there is none: on Android and iOS (the app is already installed),
 * in the browser when the app runs installed, when the user dismissed it or when the browser has no way to install.
 */
@Composable
expect fun rememberInstallApp(): InstallApp?

/** The notice that offers to install the web app; nothing is drawn when [rememberInstallApp] has no offer. */
@Composable
fun InstallAppNotice(modifier: Modifier = Modifier) {
    val offer = rememberInstallApp() ?: return
    InlineNotice(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        title = stringResource(Res.string.install_title),
        text = stringResource(if (offer.kind == InstallKind.Native) Res.string.install_body else Res.string.install_ios_body),
        actions = {
            when (offer.kind) {
                InstallKind.Native -> {
                    TextButton(onClick = offer.dismiss) { Text(stringResource(Res.string.install_not_now)) }
                    Button(onClick = offer.install) { Text(stringResource(Res.string.install_action)) }
                }
                InstallKind.IosInstructions ->
                    TextButton(onClick = offer.dismiss) { Text(stringResource(Res.string.install_ios_got_it)) }
            }
        },
    )
}

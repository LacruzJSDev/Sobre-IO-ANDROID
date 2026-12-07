package dev.lacruzjs.sobreio.ui.help

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.lacruzjs.sobreio.domain.model.AppLink
import dev.lacruzjs.sobreio.domain.model.urlWithAnchor
import org.koin.compose.viewmodel.koinViewModel

/** Where the help is, for the screens and ⓘ sheets that offer it (D-60). */
class HelpLinks(private val faq: AppLink?) {

    /**
     * The help page in the app's language, or one question of it when [anchor] is given (the anchors are the same in
     * both languages). Null while the address is unknown, and then nothing offers the help.
     */
    fun faqUrl(languageTag: String, anchor: String? = null): String? =
        faq?.let { urlWithAnchor(it.urlFor(languageTag), anchor) }

    companion object {
        val None = HelpLinks(null)
    }
}

val LocalHelpLinks = compositionLocalOf { HelpLinks.None }

/** Makes the help address available to everything inside, for the signed-in user. */
@Composable
fun HelpLinksProvider(userId: String, content: @Composable () -> Unit) {
    val viewModel = koinViewModel<HelpLinksViewModel>(key = userId)
    val faq by viewModel.faq.collectAsStateWithLifecycle()
    val links = remember(faq) { HelpLinks(faq) }
    CompositionLocalProvider(LocalHelpLinks provides links, content = content)
}

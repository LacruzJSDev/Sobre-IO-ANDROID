package dev.lacruzjs.sobreio.ui.help

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.lacruzjs.sobreio.data.repository.AppLinksRepository
import dev.lacruzjs.sobreio.domain.model.AppLink
import dev.lacruzjs.sobreio.ui.loading.revalidate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Reads where the help lives (D-60) once the user is signed in. A failed read, or a database without the link, leaves
 * [faq] null and every help entry stays hidden: help is never a reason for an error.
 */
class HelpLinksViewModel(private val links: AppLinksRepository) : ViewModel() {

    private val _faq = MutableStateFlow<AppLink?>(null)
    val faq: StateFlow<AppLink?> = _faq.asStateFlow()

    init {
        viewModelScope.launch {
            revalidate(onRefreshing = {}) {
                links.getFaq().onSuccess { _faq.value = it }
            }
        }
    }
}

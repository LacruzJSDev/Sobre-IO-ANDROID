package dev.lacruzjs.sobreio.ui.help

import dev.lacruzjs.sobreio.domain.error.AppError
import dev.lacruzjs.sobreio.fake.FakeAppLinksRepository
import dev.lacruzjs.sobreio.fake.FakeAppLinksRepository.Companion.FAQ
import dev.lacruzjs.sobreio.testing.MainDispatcherTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HelpLinksViewModelTest : MainDispatcherTest() {

    @Test
    fun theHelpAddressIsReadOnStart() {
        assertEquals(FAQ, HelpLinksViewModel(FakeAppLinksRepository()).faq.value)
    }

    @Test
    fun aFailedReadOrAMissingLinkLeavesNoHelpInsteadOfAnError() {
        assertNull(HelpLinksViewModel(FakeAppLinksRepository(Result.failure(AppError.Network))).faq.value)
        assertNull(HelpLinksViewModel(FakeAppLinksRepository(Result.success(null))).faq.value)
    }

    @Test
    fun theHelpLinksPickTheLanguageAndTheQuestion() {
        val links = HelpLinks(FAQ)
        assertEquals(FAQ.urlEs, links.faqUrl("es-ES"))
        assertEquals("${FAQ.urlEn}#libre-de-verdad", links.faqUrl("en", "libre-de-verdad"))
        assertNull(HelpLinks.None.faqUrl("es-ES", "periodos"))
    }
}

package dev.lacruzjs.sobreio.domain.model

import dev.lacruzjs.sobreio.fake.FakeAppLinksRepository.Companion.FAQ
import kotlin.test.Test
import kotlin.test.assertEquals

class AppLinkTest {

    @Test
    fun anySpanishLocaleGetsTheSpanishPageAndEverythingElseTheEnglishOne() {
        assertEquals(FAQ.urlEs, FAQ.urlFor("es-ES"))
        assertEquals(FAQ.urlEs, FAQ.urlFor("es-MX"))
        assertEquals(FAQ.urlEn, FAQ.urlFor("en-GB"))
        assertEquals(FAQ.urlEn, FAQ.urlFor("fr-FR"))
    }

    @Test
    fun anAnchorPointsAtOneQuestionAndReplacesAnExistingOne() {
        assertEquals("https://x.test/faq/#periodos", urlWithAnchor("https://x.test/faq/", "periodos"))
        assertEquals("https://x.test/faq/#periodos", urlWithAnchor("https://x.test/faq/#sin-asignar", "periodos"))
        assertEquals("https://x.test/faq/", urlWithAnchor("https://x.test/faq/", null))
        assertEquals("https://x.test/faq/", urlWithAnchor("https://x.test/faq/", " "))
    }
}

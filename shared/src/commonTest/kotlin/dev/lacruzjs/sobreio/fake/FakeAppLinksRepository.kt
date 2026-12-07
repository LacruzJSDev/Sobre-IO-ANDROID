package dev.lacruzjs.sobreio.fake

import dev.lacruzjs.sobreio.data.repository.AppLinksRepository
import dev.lacruzjs.sobreio.domain.model.AppLink

/** A scripted answer for the help link. */
class FakeAppLinksRepository(
    var faq: Result<AppLink?> = Result.success(FAQ),
) : AppLinksRepository {

    override suspend fun getFaq() = faq

    companion object {
        val FAQ = AppLink("https://example.test/preguntas-frecuentes/", "https://example.test/en/faq/")
    }
}

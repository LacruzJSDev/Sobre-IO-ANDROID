package dev.lacruzjs.sobreio.data.repository

import dev.lacruzjs.sobreio.data.remote.safeCall
import dev.lacruzjs.sobreio.domain.model.AppLink
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

class SupabaseAppLinksRepository(client: SupabaseClient) : AppLinksRepository {

    private val postgrest = client.postgrest

    override suspend fun getFaq(): Result<AppLink?> = safeCall {
        postgrest.from("app_links")
            .select { filter { eq("key", FAQ_KEY) } }
            .decodeList<AppLinkDto>()
            .firstOrNull()
            ?.let { AppLink(it.urlEs, it.urlEn) }
    }

    @Serializable
    private data class AppLinkDto(
        @SerialName("url_es") val urlEs: String,
        @SerialName("url_en") val urlEn: String,
    )

    private companion object {
        const val FAQ_KEY = "faq"
    }
}

package dev.lacruzjs.sobreio.domain.model

/**
 * An address on the website that the app opens, in both languages (`app_links`, D-60). The database holds it, so the app
 * has no URL of its own and a new domain needs no release.
 */
data class AppLink(val urlEs: String, val urlEn: String) {
    /** The address in the app's language: Spanish for any Spanish locale, English for everything else. */
    fun urlFor(languageTag: String): String = if (languageTag.lowercase().startsWith("es")) urlEs else urlEn
}

/** [url] pointing at one section of the page; the anchors are the same in every language. A blank anchor is the page itself. */
fun urlWithAnchor(url: String, anchor: String?): String {
    if (anchor.isNullOrBlank()) return url
    return url.substringBefore('#') + "#" + anchor
}

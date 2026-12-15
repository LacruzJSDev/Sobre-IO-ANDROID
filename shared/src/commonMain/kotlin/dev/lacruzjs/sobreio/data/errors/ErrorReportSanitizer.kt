package dev.lacruzjs.sobreio.data.errors

import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.exception.PostgrestRestException

/**
 * Turns an exception into the parts of an [ErrorReport] without anything about the person (D-62). Pure, so it is tested
 * on every platform's frame format.
 *
 * - A Supabase error keeps only its short text (`error`) and its code: its full message carries the request URL (with
 *   filters and search text), the headers and the row values of `details`.
 * - Any other message loses URLs, tokens, e-mail addresses and amounts, and is cut.
 * - The stack keeps the frames and the types of the causes, never their messages.
 */
object ErrorReportSanitizer {

    /** The app's own code: the first of its frames names the bug. The error reporting itself is left out. */
    private const val APP_PACKAGE = "dev.lacruzjs.sobreio"
    private const val REPORTING_PACKAGE = "dev.lacruzjs.sobreio.data.errors"

    data class Parts(
        val errorType: String,
        val errorCode: String?,
        val message: String?,
        val stackTrace: String?,
        val topFrame: String?,
    )

    fun describe(error: Throwable): Parts {
        val stack = sanitizeStack(error.stackTraceToString())
        return Parts(
            errorType = error::class.simpleName ?: "Throwable",
            errorCode = codeOf(error),
            message = messageOf(error),
            stackTrace = stack,
            topFrame = topFrame(stack),
        )
    }

    internal fun codeOf(error: Throwable): String? = when (error) {
        is PostgrestRestException -> error.code ?: error.statusCode.toString()
        is AuthRestException -> error.errorCode?.value ?: error.statusCode.toString()
        is RestException -> error.statusCode.toString()
        else -> null
    }

    internal fun messageOf(error: Throwable): String? = when (error) {
        is RestException -> scrub(error.error)
        else -> error.message?.let(::scrub)
    }?.takeIf { it.isNotBlank() }

    /** Removes what could name the person or their money, and cuts to [MAX_MESSAGE] characters. */
    fun scrub(text: String): String {
        // supabase-kt and Ktor append the request after these markers
        val head = MARKERS.fold(text) { acc, marker -> acc.substringBefore(marker) }
        return head
            .replace(URL, "<url>")
            .replace(BEARER, "Bearer <token>")
            .replace(JWT, "<token>")
            .replace(EMAIL, "<email>")
            .replace(UUID, "<id>")
            .replace(NUMBER, "<n>")
            .trim()
            .take(MAX_MESSAGE)
    }

    /**
     * Keeps every frame line and, of a header line ("Type: message", "Caused by: Type: message"), only the type. JVM
     * frames start with "at", Kotlin/Native ones with "at <n>", the browser's with "at" or "name@url".
     */
    fun sanitizeStack(trace: String): String? = trace.lineSequence()
        .map { it.trimEnd() }
        .filter { it.isNotBlank() }
        .map { line ->
            val trimmed = line.trimStart()
            when {
                trimmed.startsWith("at ") || trimmed.startsWith("...") -> scrubFrame(line)
                '@' in trimmed && !trimmed.contains(' ') -> scrubFrame(line)
                else -> headerType(trimmed)
            }
        }
        .joinToString("\n")
        .take(MAX_STACK)
        .takeIf { it.isNotBlank() }

    /** The app's first frame, without addresses, offsets or line numbers, so one bug keeps its fingerprint across builds. */
    fun topFrame(stack: String?): String? = stack?.lineSequence()
        ?.mapNotNull { APP_SYMBOL.find(it)?.value }
        ?.firstOrNull { !it.startsWith(REPORTING_PACKAGE) }
        ?.take(300)

    private fun headerType(line: String): String {
        val prefix = HEADER_PREFIXES.firstOrNull { line.startsWith(it) }.orEmpty()
        val rest = line.removePrefix(prefix)
        return prefix + rest.substringBefore(':').trim().take(200)
    }

    /** A frame names code, not data, but a browser frame carries the page URL with its query. */
    private fun scrubFrame(line: String): String = line.replace(QUERY, "")

    private val MARKERS = listOf("\nURL:", "URL: ", "\nHeaders:", "Headers:", "\nHttp method:", "Hint:", "Details:")
    private val HEADER_PREFIXES = listOf("Caused by: ", "Suppressed: ")
    private val URL = Regex("""https?://\S+""")
    private val QUERY = Regex("""\?[^\s:)]*""")
    private val BEARER = Regex("""Bearer\s+\S+""", RegexOption.IGNORE_CASE)
    private val JWT = Regex("""eyJ[\w-]+\.[\w-]+\.[\w-]+""")
    private val EMAIL = Regex("""[\w.+-]+@[\w-]+\.[\w.-]+""")
    private val UUID = Regex("""[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}""")
    private val NUMBER = Regex("""\b\d+(?:[.,]\d+)*\b""")
    private val APP_SYMBOL = Regex("""dev\.lacruzjs\.sobreio[\w.$#<>-]*""")

    const val MAX_MESSAGE = 1000
    const val MAX_STACK = 16000
}

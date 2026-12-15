package dev.lacruzjs.sobreio.data.errors

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ErrorReportSanitizerTest {

    @Test
    fun aMessageLosesTheRequestAndAnythingAboutThePerson() {
        val text = "Failed for ana.garcia@example.com on 1.298,15 € in group 8a1e5f0c-3d7b-4c55-9d2e-6b0f1a2c3d4e " +
            "with Bearer abc.def and eyJhbGciOi.eyJzdWIi.c2lnbmF0dXJl\nURL: https://x.supabase.co/rest/v1/rpc/search_movements?p_text=Mercadona" +
            "\nHeaders: [Authorization=Bearer secret]"
        val clean = ErrorReportSanitizer.scrub(text)
        assertEquals("Failed for <email> on <n> € in group <id> with Bearer <token> and <token>", clean)
    }

    @Test
    fun aBareUrlInAMessageIsHidden() {
        assertEquals("Could not open <url> now", ErrorReportSanitizer.scrub("Could not open https://sobreio.app/faq?x=1 now"))
    }

    @Test
    fun aLongMessageIsCut() {
        assertEquals(ErrorReportSanitizer.MAX_MESSAGE, ErrorReportSanitizer.scrub("x".repeat(5000)).length)
    }

    @Test
    fun theStackKeepsFramesAndTheTypesOfItsCausesOnly() {
        val jvm = """
            java.lang.IllegalStateException: Envelope Comida has 120.50 left
            	at dev.lacruzjs.sobreio.ui.envelopes.EnvelopesViewModel.load(EnvelopesViewModel.kt:88)
            	at kotlinx.coroutines.DispatchedTask.run(DispatchedTask.kt:108)
            Caused by: java.lang.NumberFormatException: For input string: "ana@x.com"
            	at java.lang.Integer.parseInt(Integer.java:652)
            	... 12 more
        """.trimIndent()
        val clean = ErrorReportSanitizer.sanitizeStack(jvm).orEmpty()
        assertEquals(
            """
            java.lang.IllegalStateException
            	at dev.lacruzjs.sobreio.ui.envelopes.EnvelopesViewModel.load(EnvelopesViewModel.kt:88)
            	at kotlinx.coroutines.DispatchedTask.run(DispatchedTask.kt:108)
            Caused by: java.lang.NumberFormatException
            	at java.lang.Integer.parseInt(Integer.java:652)
            	... 12 more
            """.trimIndent(),
            clean,
        )
        assertFalse("Comida" in clean || "ana@x.com" in clean)
    }

    @Test
    fun theTopFrameIsTheAppsFirstWithoutLineOrAddress() {
        val jvm = "java.lang.Error\n\tat kotlinx.Foo.bar(Foo.kt:1)\n\tat dev.lacruzjs.sobreio.ui.tags.TagsViewModel.merge(TagsViewModel.kt:207)"
        assertEquals("dev.lacruzjs.sobreio.ui.tags.TagsViewModel.merge", ErrorReportSanitizer.topFrame(jvm))

        val native = "kotlin.IllegalStateException\n    at 0   iosApp   0x0000000102f1a2c4   kfun:kotlin.Throwable#<init>(){} + 96\n" +
            "    at 1   iosApp   0x0000000102f3b1a8   kfun:dev.lacruzjs.sobreio.ui.groups.GroupsViewModel#load(){} + 412 (/src/GroupsViewModel.kt:51:9)"
        assertEquals("dev.lacruzjs.sobreio.ui.groups.GroupsViewModel#load", ErrorReportSanitizer.topFrame(native))
    }

    @Test
    fun theReportingCodeIsNeverTheTopFrame() {
        val stack = "java.lang.Error\n\tat dev.lacruzjs.sobreio.data.errors.ErrorReporter.build(ErrorReporter.kt:1)\n\tat dev.lacruzjs.sobreio.App.run(App.kt:2)"
        assertEquals("dev.lacruzjs.sobreio.App.run", ErrorReportSanitizer.topFrame(stack))
        assertNull(ErrorReportSanitizer.topFrame("java.lang.Error\n\tat kotlinx.Foo.bar(Foo.kt:1)"))
    }

    @Test
    fun aBrowserFrameLosesThePageQuery() {
        val js = "TypeError\n    at dev.lacruzjs.sobreio.ui.Foo.bar (https://sobreio.app/app/composeApp.wasm?v=3&token=x:wasm-function[12]:0x1a)"
        val clean = ErrorReportSanitizer.sanitizeStack(js).orEmpty()
        assertFalse("token" in clean)
        assertTrue("dev.lacruzjs.sobreio.ui.Foo.bar" in clean)
    }

    @Test
    fun describeNamesThePlainException() {
        val parts = ErrorReportSanitizer.describe(IllegalArgumentException("bad 42"))
        assertEquals("IllegalArgumentException", parts.errorType)
        assertEquals("bad <n>", parts.message)
        assertNull(parts.errorCode)
    }
}

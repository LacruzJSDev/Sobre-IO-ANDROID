package dev.lacruzjs.sobreio.data.errors

import dev.lacruzjs.sobreio.domain.error.AppError
import kotlinx.coroutines.CancellationException
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ErrorReporterTest {

    private val storage = ErrorReportStorage.InMemory()
    private val device = DeviceDetails(platform = "android", osVersion = "16 (API 36)", deviceModel = "Google Pixel 9")

    @BeforeTest
    fun setUp() {
        ErrorReporter.install(storage, device, appVersion = "1.5.0", now = { "2026-12-15T10:00:00Z" })
    }

    @Test
    fun anUnexpectedFailureIsQueuedWithItsContext() {
        ErrorReporter.setLocale("es-ES")
        ErrorReporter.onScreen("Groups", null)
        ErrorReporter.onScreen("Group", "g1")
        ErrorReporter.reportUnexpected(AppError.Unknown(IllegalStateException("boom")))

        val report = ErrorReporter.peek(10).single()
        assertEquals(ErrorReport.UNEXPECTED, report.kind)
        assertEquals("IllegalStateException", report.errorType)
        assertEquals("Group", report.screen)
        assertEquals("g1", report.groupId)
        assertEquals(listOf("Groups", "Group"), report.breadcrumbs.map { it.screen })
        assertEquals("1.5.0", report.appVersion)
        assertEquals("android", report.platform)
        assertEquals("es-ES", report.locale)
        assertEquals(ErrorReporter.sessionId, report.sessionId)
        assertEquals(1, ErrorReporter.pending.value)
    }

    @Test
    fun expectedFailuresAndCancellationAreNotReported() {
        ErrorReporter.reportUnexpected(AppError.Network)
        ErrorReporter.reportUnexpected(AppError.BusinessRule("FZ002"))
        ErrorReporter.reportUnexpected(CancellationException("gone"))
        assertEquals(0, ErrorReporter.pending.value)
    }

    @Test
    fun theSameBugIsReportedAtMostThreeTimesPerRun() {
        repeat(10) { ErrorReporter.reportUnexpected(IllegalStateException("loop")) }
        assertEquals(ErrorReporter.MAX_SAME_PER_RUN, ErrorReporter.pending.value)
    }

    @Test
    fun aCrashIsWrittenToTheStoreAndSurvivesTheNextLaunch() {
        ErrorReporter.recordCrash(NullPointerException())
        assertTrue(storage.read().orEmpty().contains("NullPointerException"))

        ErrorReporter.install(storage, device, appVersion = "1.5.0")
        val report = ErrorReporter.peek(10).single()
        assertEquals(ErrorReport.CRASH, report.kind)
        assertEquals(1, ErrorReporter.pending.value)
    }

    @Test
    fun aBrowserErrorIsCleanedLikeAKotlinOne() {
        ErrorReporter.recordCrash("TypeError", "x is undefined for ana@x.com", "TypeError: x\n    at dev.lacruzjs.sobreio.ui.Foo.bar (app.wasm?t=1)")
        val report = ErrorReporter.peek(1).single()
        assertEquals("TypeError", report.errorType)
        assertEquals("x is undefined for <email>", report.message)
        assertEquals("dev.lacruzjs.sobreio.ui.Foo.bar", report.topFrame)
    }

    @Test
    fun sentReportsLeaveTheQueueAndLaterOnesStay() {
        ErrorReporter.reportUnexpected(IllegalStateException("a"))
        val sent = ErrorReporter.peek(20)
        ErrorReporter.reportUnexpected(IllegalArgumentException("b"))
        ErrorReporter.remove(sent)
        assertEquals(listOf("IllegalArgumentException"), ErrorReporter.peek(20).map { it.errorType })
        assertEquals(1, ErrorReporter.pending.value)
    }

    @Test
    fun theQueueKeepsTheNewestOnly() {
        repeat(ErrorReporter.MAX_QUEUED + 5) { i -> ErrorReporter.recordCrash("E$i", null, null) }
        val queued = ErrorReporter.peek(100)
        assertEquals(ErrorReporter.MAX_QUEUED, queued.size)
        assertEquals("E5", queued.first().errorType)
    }

    @Test
    fun aBrokenStoreStartsEmpty() {
        storage.write("not json")
        ErrorReporter.install(storage, device)
        assertEquals(0, ErrorReporter.pending.value)
        assertNull(ErrorReporter.peek(1).firstOrNull())
    }
}

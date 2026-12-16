package dev.lacruzjs.sobreio.data.errors

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ErrorReportUploaderTest {

    private val sent = mutableListOf<List<ErrorReport>>()
    private var failing = false
    private val sender = ErrorReportSender { batch ->
        if (failing) error("offline")
        sent += batch
        batch.size
    }

    @BeforeTest
    fun setUp() {
        ErrorReporter.install(ErrorReportStorage.InMemory(), DeviceDetails("ios", "26.1", "iPhone17,1"))
    }

    @Test
    fun nothingIsSentWithoutASession() = runTest {
        val signedIn = MutableStateFlow(false)
        val job = launch { ErrorReportUploader(sender, signedIn, settle = 10).run() }
        ErrorReporter.recordCrash("E", null, null)
        advanceUntilIdle()
        assertEquals(0, sent.size)

        signedIn.value = true
        advanceUntilIdle()
        assertEquals(1, sent.single().size)
        assertEquals(0, ErrorReporter.pending.value)
        job.cancel()
    }

    @Test
    fun aLongQueueGoesInBatchesOfTwenty() = runTest {
        repeat(45) { i -> ErrorReporter.recordCrash("E$i", null, null) }
        ErrorReportUploader(sender, MutableStateFlow(true), settle = 0).flush()
        assertEquals(listOf(20, 20, 5), sent.map { it.size })
        assertEquals(0, ErrorReporter.pending.value)
    }

    @Test
    fun aPersonWhoObjectedSendsNothingAndTheQueueIsDropped() = runTest {
        ErrorReporter.recordCrash("E", null, null)
        ErrorReportUploader(sender, MutableStateFlow(true), consent = { false }, settle = 0).flush()

        assertEquals(0, sent.size)
        assertEquals(0, ErrorReporter.pending.value)
        ErrorReporter.recordCrash("F", null, null)
        assertEquals(0, ErrorReporter.pending.value, "nothing more is queued in this run")
    }

    @Test
    fun anUnansweredConsentKeepsTheReports() = runTest {
        ErrorReporter.recordCrash("E", null, null)
        ErrorReportUploader(sender, MutableStateFlow(true), consent = { error("offline") }, settle = 0).flush()

        assertEquals(0, sent.size)
        assertEquals(1, ErrorReporter.pending.value)
    }

    @Test
    fun allowingAgainQueuesAgain() = runTest {
        ErrorReporter.setEnabled(false)
        ErrorReporter.setEnabled(true)
        ErrorReporter.recordCrash("E", null, null)
        assertEquals(1, ErrorReporter.pending.value)
    }

    @Test
    fun aFailedSendKeepsTheReportsForLater() = runTest {
        ErrorReporter.recordCrash("E", null, null)
        failing = true
        ErrorReportUploader(sender, MutableStateFlow(true), settle = 0).flush()
        assertEquals(1, ErrorReporter.pending.value)

        failing = false
        ErrorReportUploader(sender, MutableStateFlow(true), settle = 0).flush()
        assertEquals(0, ErrorReporter.pending.value)
    }
}

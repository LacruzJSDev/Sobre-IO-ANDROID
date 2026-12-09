package dev.lacruzjs.sobreio.data.repository

import dev.lacruzjs.sobreio.domain.error.AppError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VoidOnceTest {

    @Test
    fun aRowAlreadyVoidedCountsAsDone() {
        val result = Result.failure<Unit>(AppError.BusinessRule("FZ005")).alreadyVoidedIsDone()

        assertTrue(result.isSuccess)
    }

    @Test
    fun anyOtherRefusalStillFails() {
        val hidden = Result.failure<Unit>(AppError.BusinessRule("FZ016")).alreadyVoidedIsDone()
        val offline = Result.failure<Unit>(AppError.Network).alreadyVoidedIsDone()

        assertEquals(AppError.BusinessRule("FZ016"), hidden.exceptionOrNull())
        assertEquals(AppError.Network, offline.exceptionOrNull())
    }
}

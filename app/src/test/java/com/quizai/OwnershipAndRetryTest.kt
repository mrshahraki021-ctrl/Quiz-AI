package com.quizai

import com.quizai.analysis.awaitConsuming
import com.quizai.data.HttpStatusException
import com.quizai.data.isTransient
import java.net.ConnectException
import java.net.SocketTimeoutException
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OwnershipAndRetryTest {
    @Test fun cancelledRequestReleasesOnlyAfterTaskCompletes() = runTest {
        var released = 0
        lateinit var finish: (Result<Int>) -> Unit
        val job = launch { awaitConsuming<Int>({ released++ }) { finish = it }; fail() }
        testScheduler.runCurrent()
        job.cancelAndJoin()
        assertEquals(0, released)
        finish(Result.success(1))
        assertEquals(1, released)
    }

    @Test fun onlyConnectionFailuresAreRetried() {
        assertTrue(isTransient(ConnectException()))
        assertFalse(isTransient(SocketTimeoutException()))
        listOf(429, 500, 502, 503).forEach { assertFalse(isTransient(HttpStatusException(it))) }
    }
}

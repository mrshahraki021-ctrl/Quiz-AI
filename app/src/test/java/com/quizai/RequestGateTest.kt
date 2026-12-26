package com.quizai

import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RequestGateTest {
    @Test fun secondRequestIsRejectedWhileFirstRuns() = runTest {
        val gate = RequestGate()
        val release = CompletableDeferred<Unit>()
        val first = async { gate.run({}) { release.await(); 1 } }
        testScheduler.runCurrent()
        assertNull(gate.run({}) { 2 })
        release.complete(Unit)
        assertEquals(1, first.await())
    }

    @Test fun timeoutCleansUpAndUnlocks() = runTest {
        val gate = RequestGate(9_000)
        var cleaned = 0
        try { gate.run({ cleaned++ }) { delay(20_000); 1 }; fail() }
        catch (_: TimeoutCancellationException) {}
        assertEquals(9_000L, testScheduler.currentTime)
        assertEquals(1, cleaned)
        assertEquals(2, gate.run({}) { 2 })
    }

    @Test fun failureCleansUpAndUnlocks() = runTest {
        val gate = RequestGate()
        var cleaned = 0
        try { gate.run<Int>({ cleaned++ }) { error("boom") }; fail() }
        catch (_: IllegalStateException) {}
        assertEquals(1, cleaned)
        assertEquals(3, gate.run({}) { 3 })
    }
}

package com.quizai

import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.withTimeout

/** One request at a time, one deadline for all of it, cleanup on every exit. */
class RequestGate(private val budgetMs: Long = 9_000) {
    private val active = AtomicBoolean(false)

    /** Returns null without running anything when a request is already active. */
    suspend fun <T : Any> run(cleanup: () -> Unit, block: suspend () -> T): T? {
        if (!active.compareAndSet(false, true)) return null
        try {
            return withTimeout(budgetMs) { block() }
        } finally {
            try { cleanup() } finally { active.set(false) }
        }
    }
}

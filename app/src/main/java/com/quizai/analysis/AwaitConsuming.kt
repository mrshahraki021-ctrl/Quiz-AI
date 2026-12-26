package com.quizai.analysis

import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Waits for a task that cannot be cancelled. A cancelled caller leaves at once,
 * but `release` runs only when the task itself has finished.
 */
internal suspend fun <T> awaitConsuming(
    release: () -> Unit,
    start: (done: (Result<T>) -> Unit) -> Unit
): T = suspendCancellableCoroutine { continuation ->
    try {
        start { result ->
            release()
            if (continuation.isActive) continuation.resumeWith(result)
        }
    } catch (error: Exception) {
        release()
        continuation.resumeWith(Result.failure(error))
    }
}

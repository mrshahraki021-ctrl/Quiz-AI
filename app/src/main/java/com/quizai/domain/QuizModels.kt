package com.quizai.domain

data class QuizOption(
    val label: String,
    val text: String,
    val bounds: QuizOptionBounds? = null
)

data class QuizQuestion(
    val question: String,
    val options: List<QuizOption>,
    val rawText: String,
    val capturedAtEpochMs: Long = System.currentTimeMillis()
)

/** Normalized image coordinates, each in the 0..1000 range. */
data class QuizOptionBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    fun isValid(): Boolean =
        left in 0..999 && top in 0..999 &&
            right in 1..1000 && bottom in 1..1000 &&
            right > left && bottom > top
}

data class QuizAnswer(
    val optionLabel: String,
    val answerText: String,
    val explanation: String,
    val confidence: Double,
    val optionBounds: QuizOptionBounds? = null,
    val requestDurationMs: Long = 0L,
    val serverProcessingMs: Long = 0L,
    val fromCache: Boolean = false,
    val fromEdgeCache: Boolean = false
)

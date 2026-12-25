package com.quizai.analysis

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.quizai.domain.QuizOption
import com.quizai.domain.QuizQuestion
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** On-device English OCR with a lossless-source enhancement retry for small or low-contrast text. */
class QuestionTextRecognizer {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun recognize(bitmap: Bitmap): QuizQuestion {
        val first = parse(awaitRecognition(bitmap))
        if (first.rawText.length >= 24 && first.options.size >= 2) return first

        val enhanced = enhanceForOcr(bitmap)
        return try {
            val second = parse(awaitRecognition(enhanced))
            val firstScore = first.rawText.length + first.options.size * 40
            val secondScore = second.rawText.length + second.options.size * 40
            if (secondScore > firstScore) second else first
        } finally {
            enhanced.recycle()
        }
    }

    private suspend fun awaitRecognition(bitmap: Bitmap): String =
        suspendCancellableCoroutine { continuation ->
            recognizer.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { result ->
                    if (continuation.isActive) continuation.resume(result.text.trim())
                }
                .addOnFailureListener { error ->
                    if (continuation.isActive) continuation.resumeWithException(error)
                }
        }

    private fun parse(rawText: String): QuizQuestion {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotBlank() }
        val optionRegex = Regex("""^\s*([A-Da-d1-4])[).:\]-]\s*(.+)$""")
        val options = lines.mapNotNull { line ->
            val match = optionRegex.find(line) ?: return@mapNotNull null
            QuizOption(match.groupValues[1].uppercase(), match.groupValues[2].trim())
        }.distinctBy { it.label }
        val questionText = lines.filterNot { optionRegex.containsMatchIn(it) }.joinToString("\n")
        return QuizQuestion(questionText, options, rawText)
    }

    private fun enhanceForOcr(source: Bitmap): Bitmap {
        val scale = minOf(1.45f, 3000f / maxOf(source.width, source.height))
            .coerceAtLeast(1f)
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val matrix = ColorMatrix().apply { setSaturation(0f) }
        val contrast = 1.28f
        val offset = -28f
        matrix.set(floatArrayOf(
            contrast, 0f, 0f, 0f, offset,
            0f, contrast, 0f, 0f, offset,
            0f, 0f, contrast, 0f, offset,
            0f, 0f, 0f, 1f, 0f
        ))
        paint.colorFilter = ColorMatrixColorFilter(matrix)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(source, null, android.graphics.Rect(0, 0, width, height), paint)
        return output
    }

    fun close() = recognizer.close()
}

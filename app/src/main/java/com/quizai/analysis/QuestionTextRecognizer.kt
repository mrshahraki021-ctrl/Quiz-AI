package com.quizai.analysis

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.quizai.domain.QuizOption
import com.quizai.domain.QuizOptionBounds
import com.quizai.domain.QuizQuestion
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Extracts question and unlabelled answer cards from screen geometry.
 * OCR stays on-device; each option receives a stable ordinal label and normalized card bounds.
 */
/**
 * Numeric-only answers (years, scores, percentages and counts) are valid choices.
 * Keep one-character choices too; reject only blank, oversized and Hint labels.
 */
internal fun isAnswerCandidateText(value: String): Boolean {
    val text = value.trim()
    return text.length in 1..80 && !text.matches(Regex("(?i)^hint\\s*\\d*$"))
}

class QuestionTextRecognizer {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    private data class OcrLine(val text: String, val box: android.graphics.Rect)

    suspend fun recognize(bitmap: Bitmap): QuizQuestion {
        // Restrict OCR to the Major question card and answer choices.
        val cropLeft = (bitmap.width * 0.10f).toInt()
        val cropTop = (bitmap.height * 0.22f).toInt()
        val cropRight = (bitmap.width * 0.90f).toInt()
        val cropBottom = (bitmap.height * 0.94f).toInt()
        val cropWidth = (cropRight - cropLeft).coerceAtLeast(1)
        val cropHeight = (cropBottom - cropTop).coerceAtLeast(1)
        // Always a separate object from `bitmap`, because awaitRecognition consumes it.
        fun crop(): Bitmap {
            val part = Bitmap.createBitmap(bitmap, cropLeft, cropTop, cropWidth, cropHeight)
            return if (part !== bitmap) part else bitmap.copy(Bitmap.Config.ARGB_8888, false)
        }
        fun toScreen(q: QuizQuestion) =
            mapBoundsToFullScreen(q, bitmap.width, bitmap.height, cropLeft, cropTop, cropWidth, cropHeight)

        val first = parse(awaitRecognition(crop()), cropWidth, cropHeight)
        if (first.rawText.length >= 24 && first.options.size >= 2) return toScreen(first)

        currentCoroutineContext().ensureActive()
        val plain = crop()
        val enhanced = try { enhanceForOcr(plain) } finally { plain.recycle() }
        val width = enhanced.width
        val height = enhanced.height
        val second = parse(awaitRecognition(enhanced), width, height)
        val firstScore = first.rawText.length + first.options.size * 90
        val secondScore = second.rawText.length + second.options.size * 90
        return toScreen(if (secondScore > firstScore) second else first)
    }

    /** Converts bounds measured inside the OCR crop into normalized full-screen coordinates. */
    private fun mapBoundsToFullScreen(
        question: QuizQuestion,
        screenWidth: Int,
        screenHeight: Int,
        cropLeft: Int,
        cropTop: Int,
        cropWidth: Int,
        cropHeight: Int
    ): QuizQuestion {
        val mapped = question.options.map { option ->
            val bounds = option.bounds ?: return@map option
            val leftPx = cropLeft + bounds.left * cropWidth / 1000f
            val topPx = cropTop + bounds.top * cropHeight / 1000f
            val rightPx = cropLeft + bounds.right * cropWidth / 1000f
            val bottomPx = cropTop + bounds.bottom * cropHeight / 1000f
            option.copy(bounds = QuizOptionBounds(
                left = (leftPx * 1000f / screenWidth).toInt().coerceIn(0, 999),
                top = (topPx * 1000f / screenHeight).toInt().coerceIn(0, 999),
                right = (rightPx * 1000f / screenWidth).toInt().coerceIn(1, 1000),
                bottom = (bottomPx * 1000f / screenHeight).toInt().coerceIn(1, 1000)
            ))
        }
        return question.copy(options = mapped)
    }

    /** Takes ownership of `bitmap` and recycles it when ML Kit has finished with it. */
    private suspend fun awaitRecognition(bitmap: Bitmap): List<OcrLine> =
        awaitConsuming(release = { bitmap.recycle() }) { done ->
            recognizer.process(InputImage.fromBitmap(bitmap, 0)).addOnCompleteListener { task ->
                done(runCatching {
                    check(task.isSuccessful) { task.exception?.message ?: "OCR failed" }
                    task.result.textBlocks.flatMap { block ->
                        block.lines.mapNotNull { line ->
                            val box = line.boundingBox
                            if (box == null || line.text.isBlank()) null
                            else OcrLine(line.text.trim(), android.graphics.Rect(box))
                        }
                    }
                })
            }
        }

    private fun parse(lines: List<OcrLine>, width: Int, height: Int): QuizQuestion {
        val ordered = lines.sortedWith(compareBy<OcrLine> { it.box.centerY() }.thenBy { it.box.left })
        // Ignore the app's top status/banner area; the actual question card is below it.
        val questionLines = ordered.filter {
            it.box.centerY() >= height * QUESTION_REGION_TOP &&
                it.box.centerY() < height * QUESTION_REGION_BOTTOM &&
                !it.text.matches(Regex("(?i)^hint\\s*\\d*$"))
        }
        val candidates = ordered.filter { line ->
            val cy = line.box.centerY()
            cy >= height * ANSWER_REGION_TOP &&
                cy <= height * ANSWER_REGION_BOTTOM &&
                isAnswerCandidateText(line.text)
        }

        // A wrapped answer is one option, not two.
        val merged = mutableListOf<OcrLine>()
        for (line in candidates.sortedBy { it.box.top }) {
            val i = merged.indexOfFirst {
                line.box.top - it.box.bottom < line.box.height() * 0.6f &&
                    kotlin.math.abs(it.box.centerX() - line.box.centerX()) < width * 0.12f
            }
            if (i < 0) merged.add(line) else merged[i] = OcrLine(
                merged[i].text + " " + line.text,
                android.graphics.Rect(merged[i].box).apply { union(line.box) })
        }
        val rows = mutableListOf<MutableList<OcrLine>>()
        for (line in merged.sortedBy { it.box.centerY() }) {
            val row = rows.firstOrNull {
                kotlin.math.abs(it.map { item -> item.box.centerY() }.average().toInt() - line.box.centerY()) <= height * ROW_TOLERANCE
            }
            if (row == null) rows.add(mutableListOf(line)) else row.add(line)
        }
        val sortedRows = rows.sortedBy { row -> row.map { it.box.centerY() }.average() }
        val optionLines = sortedRows.flatMap { row -> row.sortedBy { it.box.centerX() } }.take(8)
        val rawText = (questionLines + optionLines).distinctBy { it.text to it.box.toShortString() }
            .sortedWith(compareBy<OcrLine> { it.box.centerY() }.thenBy { it.box.left })
            .joinToString("\n") { it.text }

        val distinctCenters = optionLines.map { it.box.centerX() }.sorted()
        val hasColumns = distinctCenters.size >= 2 &&
            distinctCenters.last() - distinctCenters.first() > width * COLUMN_SPLIT_THRESHOLD
        val rowCenters = sortedRows.map { row -> row.map { it.box.centerY() }.average().toInt() }.sorted()
        val rowGap = rowCenters.zipWithNext().map { it.second - it.first }.filter { it > 0 }.minOrNull()
        val cardHeight = if (rowGap != null) (rowGap * 0.72f).toInt().coerceIn((height * 0.075f).toInt(), (height * 0.14f).toInt())
            else (height * 0.12f).toInt()
        val cardWidth = if (hasColumns) (width * 0.34f).toInt() else (width * 0.82f).toInt()

        val options = optionLines.mapIndexed { index, line ->
            val cx = line.box.centerX()
            val cy = line.box.centerY()
            val left = (cx - cardWidth / 2).coerceIn(0, width - 1)
            val top = (cy - cardHeight / 2).coerceIn(0, height - 1)
            val right = (left + cardWidth).coerceAtMost(width)
            val bottom = (top + cardHeight).coerceAtMost(height)
            QuizOption(
                label = (index + 1).toString(),
                text = line.text,
                bounds = QuizOptionBounds(
                    left = (left * 1000f / width).toInt().coerceIn(0, 999),
                    top = (top * 1000f / height).toInt().coerceIn(0, 999),
                    right = (right * 1000f / width).toInt().coerceIn(1, 1000),
                    bottom = (bottom * 1000f / height).toInt().coerceIn(1, 1000)
                )
            )
        }
        val questionText = questionLines.joinToString("\n") { it.text }.trim()
        return QuizQuestion(questionText, options, rawText)
    }

    private fun enhanceForOcr(source: Bitmap): Bitmap {
        val scale = minOf(1.45f, 3000f / maxOf(source.width, source.height)).coerceAtLeast(1f)
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val contrast = 1.28f
        val offset = -28f
        val grayscaleContrast = ColorMatrix(floatArrayOf(
            0.213f * contrast, 0.715f * contrast, 0.072f * contrast, 0f, offset,
            0.213f * contrast, 0.715f * contrast, 0.072f * contrast, 0f, offset,
            0.213f * contrast, 0.715f * contrast, 0.072f * contrast, 0f, offset,
            0f, 0f, 0f, 1f, 0f
        ))
        paint.colorFilter = ColorMatrixColorFilter(grayscaleContrast)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(source, null, android.graphics.Rect(0, 0, width, height), paint)
        return output
    }

    fun close() = recognizer.close()

    companion object {
        private const val QUESTION_REGION_TOP = 0.10f
        private const val QUESTION_REGION_BOTTOM = 0.52f
        private const val ANSWER_REGION_TOP = 0.52f
        private const val ANSWER_REGION_BOTTOM = 0.98f
        private const val ROW_TOLERANCE = 0.045f
        private const val COLUMN_SPLIT_THRESHOLD = 0.18f
    }
}

package com.quizai.analysis
import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.quizai.domain.QuizOption
import com.quizai.domain.QuizQuestion
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Bundled ML Kit Latin OCR fallback; Persian text requires a Persian-capable model/backend. */
class QuestionTextRecognizer {
 private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
 suspend fun recognize(bitmap: Bitmap): QuizQuestion = suspendCancellableCoroutine { continuation ->
  recognizer.process(InputImage.fromBitmap(bitmap, 0))
   .addOnSuccessListener { result ->
    val raw = result.text.trim()
    val lines = raw.lines().map { it.trim() }.filter { it.isNotBlank() }
    val optionRegex = Regex("""^([A-Da-d1-4])[).:-]\s*(.+)$""")
    val options = lines.mapNotNull { line ->
     val match = optionRegex.find(line) ?: return@mapNotNull null
     QuizOption(match.groupValues[1].uppercase(), match.groupValues[2].trim())
    }
    val questionText = lines.filterNot { optionRegex.containsMatchIn(it) }.joinToString("\n")
    if (continuation.isActive) continuation.resume(QuizQuestion(questionText, options, raw))
   }
   .addOnFailureListener { error -> if (continuation.isActive) continuation.resumeWithException(error) }
 }
 fun close() = recognizer.close()
}

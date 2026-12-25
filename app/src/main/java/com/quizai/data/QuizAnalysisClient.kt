package com.quizai.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.quizai.domain.QuizAnswer
import com.quizai.domain.QuizQuestion
import com.quizai.domain.QuizOptionBounds
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import android.util.Base64

class QuizAnalysisClient(
    private val endpoint: String,
    private val connectTimeoutMs: Int = 15000,
    private val readTimeoutMs: Int = 45000
) {
    fun analyze(question: QuizQuestion, screenshot: Bitmap): Result<QuizAnswer> = runCatching {
        require(endpoint.startsWith("https://")) { "آدرس امن سرویس تحلیل تنظیم نشده است." }

        val imageBytes = encodeForVision(screenshot)
        val payload = JSONObject().apply {
            put("question", question.question)
            put("rawText", question.rawText)
            put("options", org.json.JSONArray().apply {
                question.options.forEach { put(JSONObject().put("label", it.label).put("text", it.text)) }
            })
            put("imageBase64", Base64.encodeToString(imageBytes, Base64.NO_WRAP))
            put("mimeType", "image/jpeg")
        }

        val connection = URL(endpoint).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            check(status in 200..299) { "سرویس تحلیل پاسخ نداد ($status): $body" }

            val json = JSONObject(body)
            val label = json.optString("optionLabel").trim()
            check(label.isNotBlank()) { "هوش مصنوعی گزینه مشخصی برنگرداند." }
            val boundsJson = json.optJSONObject("optionBounds")
            val bounds = boundsJson?.let { boundsObject ->
                QuizOptionBounds(
                    left = boundsObject.optInt("left", -1),
                    top = boundsObject.optInt("top", -1),
                    right = boundsObject.optInt("right", -1),
                    bottom = boundsObject.optInt("bottom", -1)
                ).takeIf { candidate -> candidate.isValid() }
            }
            QuizAnswer(
                optionLabel = label,
                answerText = json.optString("answerText"),
                explanation = json.optString("explanation"),
                confidence = json.optDouble("confidence", 0.0).coerceIn(0.0, 1.0),
                optionBounds = bounds
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun encodeForVision(source: Bitmap): ByteArray {
        val maxDimension = 1600
        val scale = minOf(1f, maxDimension.toFloat() / maxOf(source.width, source.height))
        val resized = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).toInt().coerceAtLeast(1),
                (source.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else source
        return try {
            ByteArrayOutputStream().use { output ->
                check(resized.compress(Bitmap.CompressFormat.JPEG, 82, output)) {
                    "آماده‌سازی تصویر برای ارسال ناموفق بود."
                }
                output.toByteArray()
            }
        } finally {
            if (resized !== source) resized.recycle()
        }
    }
}

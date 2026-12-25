package com.quizai.data

import com.quizai.domain.QuizAnswer
import com.quizai.domain.QuizOptionBounds
import com.quizai.domain.QuizQuestion
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import android.os.SystemClock

/** Text-only request client. No screenshot or image bytes leave the device. */
class QuizAnalysisClient(
    private val endpoint: String,
    private val connectTimeoutMs: Int = 3500,
    private val readTimeoutMs: Int = 7500
) {
    fun analyze(question: QuizQuestion): Result<QuizAnswer> = runCatching {
        require(endpoint.startsWith("https://")) { "آدرس امن سرویس تحلیل تنظیم نشده است." }
        val rawText = question.rawText.trim()
        require(rawText.isNotBlank()) { "متن سؤال از تصویر تشخیص داده نشد." }
        require(question.options.size >= 2) { "حداقل دو گزینه مستقل از تصویر تشخیص داده نشد." }
        val payload = JSONObject().apply {
            put("question", question.question)
            // The structured question and options already contain the OCR result; send full OCR only as a fallback.
            put("rawText", if (question.question.isBlank()) rawText else "")
            put("options", JSONArray().apply {
                question.options.forEach { option ->
                    put(JSONObject().apply {
                        put("label", option.label)
                        put("text", option.text)
                        option.bounds?.let { bounds ->
                            put("bounds", JSONObject().apply {
                                put("left", bounds.left)
                                put("top", bounds.top)
                                put("right", bounds.right)
                                put("bottom", bounds.bottom)
                            })
                        }
                    })
                }
            })
        }
        val requestBody = payload.toString().toByteArray(Charsets.UTF_8)
        val requestStartedAt = SystemClock.elapsedRealtime()
        val connection = URL(endpoint).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.doOutput = true
            connection.useCaches = false
            connection.setFixedLengthStreamingMode(requestBody.size)
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Connection", "keep-alive")
            connection.outputStream.use { it.write(requestBody) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            check(status in 200..299) { "سرویس تحلیل پاسخ نداد ($status): $body" }
            val json = JSONObject(body)
            val label = json.optString("optionLabel").trim()
            check(label.isNotBlank()) { "هوش مصنوعی گزینه مشخصی برنگرداند." }
            val boundsJson = json.optJSONObject("optionBounds")
            val bounds = boundsJson?.let {
                QuizOptionBounds(
                    left = it.optInt("left", -1),
                    top = it.optInt("top", -1),
                    right = it.optInt("right", -1),
                    bottom = it.optInt("bottom", -1)
                ).takeIf { value -> value.isValid() }
            }
            QuizAnswer(
                optionLabel = label,
                answerText = json.optString("answerText"),
                explanation = json.optString("explanation"),
                confidence = json.optDouble("confidence", 0.0).coerceIn(0.0, 1.0),
                optionBounds = bounds,
                requestDurationMs = SystemClock.elapsedRealtime() - requestStartedAt,
                serverProcessingMs = json.optLong("serverProcessingMs", 0L).coerceAtLeast(0L),
                fromEdgeCache = json.optBoolean("cacheHit", false)
            )
        } finally { connection.disconnect() }
    }
}

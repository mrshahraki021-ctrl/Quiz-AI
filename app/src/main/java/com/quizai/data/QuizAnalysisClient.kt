package com.quizai.data

import android.os.SystemClock
import com.quizai.domain.QuizAnswer
import com.quizai.domain.QuizOptionBounds
import com.quizai.domain.QuizQuestion
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Text-only request client with one bounded retry for transient network/provider failures. */
class QuizAnalysisClient(
    private val endpoint: String,
    private val connectTimeoutMs: Int = 5000,
    private val readTimeoutMs: Int = 15000
) {
    fun analyze(question: QuizQuestion): Result<QuizAnswer> = runCatching {
        require(endpoint.startsWith("https://")) { "آدرس امن سرویس تحلیل تنظیم نشده است." }
        val rawText = question.rawText.trim()
        require(rawText.isNotBlank()) { "متن سؤال از تصویر تشخیص داده نشد." }
        require(question.options.size >= 2) { "حداقل دو گزینه مستقل از تصویر تشخیص داده نشد." }

        val payload = JSONObject().apply {
            put("question", question.question)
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
        var lastTransientError: Exception? = null

        for (attempt in 0..1) {
            try {
                return@runCatching executeRequest(requestBody)
            } catch (error: Exception) {
                val retryable = error is IOException
                if (!retryable || attempt == 1) {
                    if (retryable) {
                        throw IllegalStateException(
                            "ارتباط با سرویس موقتاً ناپایدار است. پس از فعال شدن دکمه، دوباره تلاش کن."
                        )
                    }
                    throw error
                }
                lastTransientError = error
                Thread.sleep(650L)
            }
        }
        throw IllegalStateException("ارتباط با سرویس موقتاً ناپایدار است.", lastTransientError)
    }

    private fun executeRequest(requestBody: ByteArray): QuizAnswer {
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
            if (status in listOf(408, 429, 500, 502, 503, 504)) {
                throw IOException("Temporary analysis service response: $status")
            }
            check(status in 200..299) { "سرویس تحلیل نتوانست سؤال را پردازش کند." }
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
            return QuizAnswer(
                optionLabel = label,
                answerText = json.optString("answerText"),
                explanation = json.optString("explanation"),
                confidence = json.optDouble("confidence", 0.0).coerceIn(0.0, 1.0),
                optionBounds = bounds,
                requestDurationMs = SystemClock.elapsedRealtime() - requestStartedAt,
                serverProcessingMs = json.optLong("serverProcessingMs", 0L).coerceAtLeast(0L),
                fromEdgeCache = json.optBoolean("cacheHit", false)
            )
        } finally {
            connection.disconnect()
        }
    }
}

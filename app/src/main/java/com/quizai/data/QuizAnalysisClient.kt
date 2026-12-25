package com.quizai.data

import com.quizai.domain.QuizAnswer
import com.quizai.domain.QuizQuestion
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class QuizAnalysisClient(private val endpoint: String, private val connectTimeoutMs: Int = 12000, private val readTimeoutMs: Int = 25000) {
    fun analyze(question: QuizQuestion): Result<QuizAnswer> = runCatching {
        require(endpoint.startsWith("https://")) { "آدرس امن سرویس تحلیل تنظیم نشده است." }
        val payload = JSONObject().apply {
            put("question", question.question)
            put("rawText", question.rawText)
            put("options", org.json.JSONArray().apply {
                question.options.forEach { put(JSONObject().put("label", it.label).put("text", it.text)) }
            })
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
            QuizAnswer(json.getString("optionLabel"), json.optString("answerText"), json.optString("explanation"), json.optDouble("confidence", 0.0).coerceIn(0.0, 1.0))
        } finally { connection.disconnect() }
    }
}

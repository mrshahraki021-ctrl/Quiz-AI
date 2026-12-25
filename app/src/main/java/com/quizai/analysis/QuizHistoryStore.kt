package com.quizai.analysis

import android.content.Context
import com.quizai.domain.QuizAnswer
import com.quizai.domain.QuizOptionBounds
import com.quizai.domain.QuizQuestion
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

class QuizHistoryStore(context: Context) {
    private val preferences = context.getSharedPreferences("quiz_history", Context.MODE_PRIVATE)

    /** Stores the complete answer and timing data; only exact question + option matches enter the local cache. */
    fun add(
        question: QuizQuestion,
        answer: QuizAnswer,
        ocrDurationMs: Long,
        networkDurationMs: Long,
        totalDurationMs: Long
    ) {
        val history = all()
        val bounds = answer.optionBounds
        history.put(JSONObject().apply {
            put("question", question.rawText)
            put("structuredQuestion", question.question)
            put("cacheKey", cacheKey(question))
            put("answer", answer.answerText)
            put("option", answer.optionLabel)
            put("explanation", answer.explanation)
            put("confidence", answer.confidence)
            put("bounds", bounds?.let {
                JSONObject().apply {
                    put("left", it.left); put("top", it.top)
                    put("right", it.right); put("bottom", it.bottom)
                }
            } ?: JSONObject.NULL)
            put("ocrMs", ocrDurationMs.coerceAtLeast(0L))
            put("networkMs", networkDurationMs.coerceAtLeast(0L))
            put("serverMs", answer.serverProcessingMs.coerceAtLeast(0L))
            put("totalMs", totalDurationMs.coerceAtLeast(0L))
            put("fromCache", answer.fromCache)
            put("createdAt", System.currentTimeMillis())
        })
        while (history.length() > 100) history.remove(0)
        preferences.edit().putString(KEY_ITEMS, history.toString()).apply()
    }

    fun findAnswer(question: QuizQuestion): QuizAnswer? {
        val target = cacheKey(question)
        if (target.isBlank()) return null
        val items = all()
        for (index in items.length() - 1 downTo 0) {
            val item = items.optJSONObject(index) ?: continue
            if (item.optString("cacheKey") != target) continue
            val label = item.optString("option")
            val answer = item.optString("answer")
            val confidence = item.optDouble("confidence", 0.0)
            if (label.isBlank() || label.equals("UNKNOWN", true) || answer.isBlank() || confidence < 0.60) continue
            val boundsJson = item.optJSONObject("bounds")
            val bounds = boundsJson?.let {
                QuizOptionBounds(
                    it.optInt("left", -1), it.optInt("top", -1),
                    it.optInt("right", -1), it.optInt("bottom", -1)
                ).takeIf { value -> value.isValid() }
            }
            return QuizAnswer(
                optionLabel = label,
                answerText = answer,
                explanation = item.optString("explanation", "پاسخ از حافظه محلی"),
                confidence = confidence,
                optionBounds = bounds,
                requestDurationMs = 0L,
                serverProcessingMs = 0L,
                fromCache = true
            )
        }
        return null
    }

    fun latestEntry(): JSONObject? {
        val items = all()
        return items.optJSONObject(items.length() - 1)
    }

    private fun cacheKey(question: QuizQuestion): String {
        val canonical = buildString {
            append(normalize(question.question.ifBlank { question.rawText }))
            append("|")
            question.options.forEach {
                append(normalize(it.label)); append(":"); append(normalize(it.text)); append("|")
            }
        }
        if (canonical.replace("|", "").isBlank()) return ""
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun normalize(value: String): String =
        value.lowercase().replace(Regex("[^a-z0-9]+"), " ").replace(Regex(" +"), " ").trim()

    fun all(): JSONArray = runCatching {
        JSONArray(preferences.getString(KEY_ITEMS, "[]"))
    }.getOrDefault(JSONArray())

    fun clear() = preferences.edit().remove(KEY_ITEMS).apply()

    companion object { private const val KEY_ITEMS = "items" }
}

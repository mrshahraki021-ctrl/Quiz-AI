package com.quizai.analysis

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class QuizHistoryStore(context: Context) {
    private val preferences = context.getSharedPreferences("quiz_history", Context.MODE_PRIVATE)
    fun add(question: String, answer: String, option: String) {
        val history = runCatching { JSONArray(preferences.getString(KEY_ITEMS, "[]")) }.getOrDefault(JSONArray())
        history.put(JSONObject().apply { put("question", question); put("answer", answer); put("option", option); put("createdAt", System.currentTimeMillis()) })
        while (history.length() > 100) history.remove(0)
        preferences.edit().putString(KEY_ITEMS, history.toString()).apply()
    }
    fun all(): JSONArray = runCatching { JSONArray(preferences.getString(KEY_ITEMS, "[]")) }.getOrDefault(JSONArray())
    fun clear() = preferences.edit().remove(KEY_ITEMS).apply()
    companion object { private const val KEY_ITEMS = "items" }
}

package com.quizai.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Diagnostic-only reader for the Football Quiz Major screen.
 * It reads visible text nodes only; it does not click, select, or automate answers.
 */
class MajorTextAccessibilityService : AccessibilityService() {
    private var lastText = ""

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.packageName?.toString() != TARGET_PACKAGE) return
        val root = rootInActiveWindow ?: return
        val collected = ArrayList<String>(24)
        collectText(root, collected, 0)
        val text = collected.distinct().joinToString("\n").take(MAX_TEXT_LENGTH).trim()
        if (text.isBlank() || text == lastText) return
        lastText = text
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putString(KEY_LAST_TEXT, text)
            .putLong(KEY_CAPTURED_AT, System.currentTimeMillis())
            .apply()
    }

    private fun collectText(node: AccessibilityNodeInfo?, output: MutableList<String>, depth: Int) {
        if (node == null || depth > MAX_DEPTH || output.size >= MAX_NODES) return
        val visibleText = node.text?.toString()?.trim().orEmpty()
        if (visibleText.isNotBlank()) output.add(visibleText)
        val description = node.contentDescription?.toString()?.trim().orEmpty()
        if (description.isNotBlank() && description != visibleText) output.add(description)
        for (index in 0 until node.childCount) {
            collectText(node.getChild(index), output, depth + 1)
            if (output.size >= MAX_NODES) break
        }
    }

    override fun onInterrupt() = Unit

    companion object {
        const val TARGET_PACKAGE = "com.boldcat.football"
        const val PREFS = "major_accessibility"
        const val KEY_LAST_TEXT = "last_text"
        const val KEY_CAPTURED_AT = "captured_at"
        private const val MAX_DEPTH = 18
        private const val MAX_NODES = 120
        private const val MAX_TEXT_LENGTH = 6000
    }
}
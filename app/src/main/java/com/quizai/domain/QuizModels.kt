package com.quizai.domain

data class QuizOption(val label: String, val text: String)
data class QuizQuestion(val question: String, val options: List<QuizOption>, val rawText: String, val capturedAtEpochMs: Long = System.currentTimeMillis())
data class QuizAnswer(val optionLabel: String, val answerText: String, val explanation: String, val confidence: Double)

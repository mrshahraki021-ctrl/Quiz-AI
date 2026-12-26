package com.quizai.analysis

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NumericAnswerCandidateTest {
    @Test fun acceptsNumericOnlyAnswers() {
        listOf("7", "12", "1998", "75%", "1,250", "3.5").forEach {
            assertTrue("Expected numeric answer to be retained: $it", isAnswerCandidateText(it))
        }
    }

    @Test fun acceptsAnswersContainingNumbers() {
        listOf("12 goals", "World Cup 1998", "3rd place").forEach {
            assertTrue("Expected mixed answer to be retained: $it", isAnswerCandidateText(it))
        }
    }

    @Test fun rejectsOnlyBlankOversizedAndHintLines() {
        assertFalse(isAnswerCandidateText(""))
        assertFalse(isAnswerCandidateText("   "))
        assertFalse(isAnswerCandidateText("Hint 2"))
        assertFalse(isAnswerCandidateText("HINT"))
        assertFalse(isAnswerCandidateText("x".repeat(81)))
    }
}

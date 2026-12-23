package dev.alinanova.tidalwatch.core.predict

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MostUsedSymptomsTest {
    private val defaults = listOf("cramps", "bloating", "back pain", "headache")

    @Test
    fun nothingLoggedGivesTheDefaults() {
        assertEquals(listOf("cramps", "bloating", "back pain"), mostUsedSymptoms(emptyMap(), 3, defaults))
    }

    @Test
    fun mostLoggedComeFirstAndTiesGoByName() {
        val logs = logsOf(
            day("2001-01-01") to listOf("nausea", "cravings", "anxious"),
            day("2001-01-02") to listOf("nausea"),
        )

        assertEquals(listOf("nausea", "anxious", "cravings"), mostUsedSymptoms(logs, 3, defaults))
    }

    @Test
    fun isToppedUpFromTheDefaultsWithoutRepeats() {
        val logs = logsOf(day("2001-01-01") to listOf("bloating"))

        assertEquals(listOf("bloating", "cramps", "back pain"), mostUsedSymptoms(logs, 3, defaults))
    }

    @Test
    fun givesFewerWhenThereIsNothingLeftToAdd() {
        assertEquals(defaults, mostUsedSymptoms(emptyMap(), 6, defaults))
    }
}

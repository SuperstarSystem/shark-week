package dev.alinanova.tidalwatch.core.predict

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FactOfDayTest {
    private val facts = listOf("one", "two", "three", "four", "five", "six", "seven")

    @Test
    fun picksWhatTheWebAppPicks() {
        // The hash of a whole date overflows 32 bits, so this also checks that it wraps.
        assertEquals("two", factOfDay(day("2024-02-28"), facts))
        assertEquals("three", factOfDay(day("2024-02-29"), facts))
    }

    @Test
    fun worksForAListOfAnyType() {
        assertEquals(1, factOfDay(day("2001-01-01"), listOf(1)))
    }
}

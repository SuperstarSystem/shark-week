package dev.alinanova.tidalwatch.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class FlowTest {
    @Test
    fun keysAreTheWebAppWords() {
        assertEquals(
            listOf("none", "spotting", "light", "medium", "heavy"),
            Flow.entries.map { it.key },
        )
    }

    @Test
    fun fromKeyReadsEachWord() {
        assertEquals(Flow.NONE, Flow.fromKey("none"))
        assertEquals(Flow.SPOTTING, Flow.fromKey("spotting"))
        assertEquals(Flow.LIGHT, Flow.fromKey("light"))
        assertEquals(Flow.MEDIUM, Flow.fromKey("medium"))
        assertEquals(Flow.HEAVY, Flow.fromKey("heavy"))
    }

    @Test
    fun fromKeyGivesNullForAnUnknownWord() {
        assertNull(Flow.fromKey("torrential"))
        assertNull(Flow.fromKey(""))
        assertNull(Flow.fromKey("Light"))
    }
}

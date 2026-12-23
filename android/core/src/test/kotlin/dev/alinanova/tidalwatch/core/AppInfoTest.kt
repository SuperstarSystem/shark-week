package dev.alinanova.tidalwatch.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AppInfoTest {
    @Test
    fun nameIsTidalWatch() {
        assertEquals("Tidal Watch", AppInfo.NAME)
    }
}

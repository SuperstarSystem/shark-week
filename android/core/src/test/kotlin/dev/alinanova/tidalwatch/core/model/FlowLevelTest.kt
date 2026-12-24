package dev.alinanova.tidalwatch.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class FlowLevelTest {
  @Test
  fun keysAreTheWebAppWords() {
    assertEquals(
        listOf("none", "spotting", "light", "medium", "heavy"),
        FlowLevel.entries.map { it.key },
    )
  }

  @Test
  fun fromKeyReadsEachWord() {
    assertEquals(FlowLevel.NONE, FlowLevel.fromKey("none"))
    assertEquals(FlowLevel.SPOTTING, FlowLevel.fromKey("spotting"))
    assertEquals(FlowLevel.LIGHT, FlowLevel.fromKey("light"))
    assertEquals(FlowLevel.MEDIUM, FlowLevel.fromKey("medium"))
    assertEquals(FlowLevel.HEAVY, FlowLevel.fromKey("heavy"))
  }

  @Test
  fun fromKeyGivesNullForAnUnknownWord() {
    assertNull(FlowLevel.fromKey("torrential"))
    assertNull(FlowLevel.fromKey(""))
    assertNull(FlowLevel.fromKey("Light"))
  }
}

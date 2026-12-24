package dev.alinanova.tidalwatch.core.lists

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PickTest {
  @Test
  fun takesThePlaceThatTheNumberFallsOn() {
    assertEquals(0, pick(3, 0.0))
    assertEquals(0, pick(3, 0.33))
    assertEquals(1, pick(3, 0.34))
    assertEquals(1, pick(3, 0.66))
    assertEquals(2, pick(3, 0.67))
    assertEquals(2, pick(3, 0.9999999999999999))
  }
}

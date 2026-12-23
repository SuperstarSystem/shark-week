package dev.alinanova.tidalwatch.core.lists

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PickTest {
  private val three = listOf("one", "two", "three")

  @Test
  fun takesTheItemThatTheNumberFallsOn() {
    assertEquals("one", pick(three, 0.0))
    assertEquals("one", pick(three, 0.33))
    assertEquals("two", pick(three, 0.34))
    assertEquals("two", pick(three, 0.66))
    assertEquals("three", pick(three, 0.67))
    assertEquals("three", pick(three, 0.9999999999999999))
  }
}

package dev.alinanova.tidalwatch.core.predict

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FactOfDayTest {
  @Test
  fun picksWhatTheWebAppPicks() {
    // The hash of a whole date overflows 32 bits, so this also checks that it wraps.
    assertEquals(1, factOfDay(day("2024-02-28"), 7))
    assertEquals(2, factOfDay(day("2024-02-29"), 7))
  }

  @Test
  fun aListOfOneHasOnlyItsFirst() {
    assertEquals(0, factOfDay(day("2001-01-01"), 1))
  }
}

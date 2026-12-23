package dev.alinanova.tidalwatch.core.predict

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ValidEndTest {
  private val start = day("2025-06-01")

  @Test
  fun keepsAnEndFromTheStartDayToTwentyDaysAfter() {
    assertEquals(start, validEnd(start, start))
    assertEquals(day("2025-06-21"), validEnd(start, day("2025-06-21")))
  }

  @Test
  fun dropsAnEndBeforeTheStartOrTooLate() {
    assertNull(validEnd(start, day("2025-05-31")))
    assertNull(validEnd(start, day("2025-06-22")))
  }

  @Test
  fun noEndStaysNoEnd() {
    assertNull(validEnd(start, null))
  }
}

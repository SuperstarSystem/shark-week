package dev.alinanova.tidalwatch.ui.common

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DaysTest {
  private val first = LocalDate.of(2024, 3, 4)
  private val last = LocalDate.of(2024, 3, 9)

  @Test
  fun `no day after the last, nor before the first`() {
    val days = Days(last, first)

    assertTrue(first in days)
    assertTrue(last in days)
    assertFalse(last.plusDays(1) in days)
    assertFalse(first.minusDays(1) in days)
    assertTrue(first.minusYears(5) in Days(last))
    assertEquals(first, days.nearest(first.minusDays(9)))
    assertEquals(last, days.nearest(last.plusDays(9)))
    assertEquals(first, Days(last).nearest(first))
  }
}

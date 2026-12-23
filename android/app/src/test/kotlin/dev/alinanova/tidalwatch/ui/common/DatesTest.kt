package dev.alinanova.tidalwatch.ui.common

import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DatesTest {
  private val date = LocalDate.of(2024, 3, 4)

  @Test
  fun `a date is written in the order of the language`() {
    assertEquals("Mon, Mar 4", niceDate(date, Locale.US))
    assertEquals("Mon 4 Mar", niceDate(date, Locale.UK))
  }

  @Test
  fun `the picker's days are midnight UTC`() {
    assertEquals(0L, pickerMillis(LocalDate.of(1970, 1, 1)))
    assertEquals(1_709_510_400_000L, pickerMillis(date))
    assertEquals(date, pickerDate(pickerMillis(date)))
    assertEquals(date, pickerDate(pickerMillis(date) + 86_399_999))
    assertEquals(LocalDate.of(1969, 12, 31), pickerDate(-1))
  }
}

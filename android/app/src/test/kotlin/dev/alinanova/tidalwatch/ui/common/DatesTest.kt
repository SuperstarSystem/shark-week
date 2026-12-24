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
  fun `a date field names the year of a day outside today's`() {
    val today = LocalDate.of(2024, 12, 31)

    assertEquals("Mon, Mar 4", fieldDate(date, today, Locale.US))
    assertEquals("Sat, Mar 4, 2023", fieldDate(date.minusYears(1), today, Locale.US))
    assertEquals("Sat, 4 Mar 2023", fieldDate(date.minusYears(1), today, Locale.UK))
    // A day of last December is in another year, however near.
    assertEquals("Tue, Dec 31, 2024", fieldDate(today, today.plusDays(1), Locale.US))
    assertEquals("Wed, Jan 1", fieldDate(today.plusDays(1), today.plusDays(1), Locale.US))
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

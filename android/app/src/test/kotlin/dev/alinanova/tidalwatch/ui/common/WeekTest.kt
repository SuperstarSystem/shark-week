package dev.alinanova.tidalwatch.ui.common

import android.content.Context
import java.time.DayOfWeek
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Which day a week starts on. */
@RunWith(RobolectricTestRunner::class)
class WeekTest {
  private fun first(app: String, phone: String = app) =
      firstDayOfWeek(calendarLocale(Locale.forLanguageTag(app), Locale.forLanguageTag(phone)))

  @Test
  fun `the region says which day is first`() {
    assertEquals(DayOfWeek.MONDAY, first("de-DE"))
    assertEquals(DayOfWeek.SUNDAY, first("en-US"))
    assertEquals(DayOfWeek.SATURDAY, first("ar-EG"))
  }

  @Test
  fun `an app language without a region takes the phone's`() {
    assertEquals(DayOfWeek.MONDAY, first("en", "de-DE"))
    assertEquals(DayOfWeek.SUNDAY, first("de", "en-US"))
    assertEquals(DayOfWeek.SATURDAY, first("en", "ar-EG"))
    assertEquals("de-US", calendarLocale(Locale.GERMAN, Locale.US).toLanguageTag())
  }

  @Test
  fun `an app language with a region keeps it`() {
    assertEquals(DayOfWeek.MONDAY, first("de-DE", "en-US"))
  }

  @Test
  fun `the day chosen in the phone's regional preferences wins`() {
    assertEquals(DayOfWeek.SATURDAY, first("en-US", "en-US-u-fw-sat"))
    assertEquals(DayOfWeek.WEDNESDAY, first("de-DE", "en-US-u-fw-wed"))
  }

  @Test
  @Config(qualifiers = "de-rDE")
  fun `the phone's own settings are read`() {
    val app: Context = RuntimeEnvironment.getApplication()

    assertEquals(DayOfWeek.MONDAY, firstDayOfWeek(app.calendarLocale(Locale.ENGLISH)))
  }
}

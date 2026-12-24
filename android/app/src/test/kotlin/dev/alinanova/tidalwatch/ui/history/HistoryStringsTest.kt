package dev.alinanova.tidalwatch.ui.history

import android.content.Context
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.ui.common.plural
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The words with something filled in, against what `renderHistory` in index.html makes of them: its
 * template pieces and `plural`, written out here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class HistoryStringsTest {
  private val words: Context = RuntimeEnvironment.getApplication()

  private val counts = listOf(0, 1, 2, 14)

  private val days = listOf("0 days", "1 day", "2 days", "14 days")

  @Test
  fun `how long it lasted`() {
    assertEquals(days, counts.map { words.plural(R.plurals.history_length, it, it) })
  }

  @Test
  fun `how long after the one before`() {
    assertEquals(
        days.map { "$it after the one before" },
        counts.map { words.plural(R.plurals.history_after, it, it) },
    )
  }

  @Test
  @Config(qualifiers = "ja")
  fun `one day is one day on a phone in a language with a single form`() {
    assertEquals("1 day", words.plural(R.plurals.history_length, 1, 1))
    assertEquals(
        "1 day after the one before",
        words.plural(R.plurals.history_after, 1, 1),
    )
  }

  @Test
  fun `the two ends of a shark week`() {
    assertEquals(
        "Mon, Mar 18 – Fri, Mar 22",
        words.getString(R.string.history_range, "Mon, Mar 18", "Fri, Mar 22"),
    )
  }

  @Test
  fun `the weekday letters, from each region's first day`() {
    fun letters(firstDay: DayOfWeek, locale: Locale = Locale.US) =
        weekdayLetters(firstDay, locale).joinToString("")

    assertEquals("MTWTFSS", letters(DayOfWeek.MONDAY))
    assertEquals("SMTWTFS", letters(DayOfWeek.SUNDAY))
    assertEquals("SSMTWTF", letters(DayOfWeek.SATURDAY))
    assertEquals("LMMJVSD", letters(DayOfWeek.MONDAY, Locale.FRANCE))
  }

  @Test
  fun `the month and a day in full follow the phone's language`() {
    assertEquals("March 2024", monthLabel(YearMonth.of(2024, 3), Locale.US))
    assertEquals("Wednesday, March 20, 2024", fullDate(LocalDate.of(2024, 3, 20), Locale.US))
    assertEquals("mars 2024", monthLabel(YearMonth.of(2024, 3), Locale.FRANCE))
  }
}

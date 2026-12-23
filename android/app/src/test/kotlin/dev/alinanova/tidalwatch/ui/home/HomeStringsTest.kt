package dev.alinanova.tidalwatch.ui.home

import android.content.Context
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.ui.common.englishPlural
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The words with a number in them, against what `renderHome` in index.html makes of 0, 1, 2 and 14:
 * its template pieces and `plural`, written out here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class HomeStringsTest {
  private val words: Context = RuntimeEnvironment.getApplication()

  private val counts = listOf(0, 1, 2, 14)

  private val days = listOf("0 days", "1 day", "2 days", "14 days")

  @Test
  fun `days until the next shark week`() {
    assertEquals(
        days.map { "About $it until the next shark week" },
        counts.map { words.englishPlural(R.plurals.status_ahead, it, it) },
    )
  }

  @Test
  fun `the hint from before`() {
    assertEquals(
        days.map { "You've often logged cramps $it before. Just a pattern, not a promise." },
        counts.map { words.englishPlural(R.plurals.hint_before, it, "cramps", it) },
    )
  }

  @Test
  @Config(qualifiers = "ja")
  fun `one day is one day on a phone in a language with a single form`() {
    assertEquals(
        "About 1 day until the next shark week",
        words.englishPlural(R.plurals.status_ahead, 1, 1),
    )
    assertEquals(
        "You've often logged cramps 1 day before. Just a pattern, not a promise.",
        words.englishPlural(R.plurals.hint_before, 1, "cramps", 1),
    )
  }

  @Test
  fun `the other lines with something filled in`() {
    assertEquals("Shark week day 14", words.getString(R.string.status_active, "14"))
    assertEquals(
        "(maybe 0–2 days). Only a guess from what you have logged.",
        words.getString(R.string.status_ahead_sub, "0", "2"),
    )
    assertEquals("Started Mon, Mar 18.", words.getString(R.string.status_active_sub, "Mon, Mar 18"))
    assertEquals(
        "After shark week you've often logged cramps. Just a pattern, not a promise.",
        words.getString(R.string.hint_after, "cramps"),
    )
    assertEquals(
        "You logged light recently. Did shark week start?",
        words.getString(R.string.start_card, "light"),
    )
  }
}

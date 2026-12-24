package dev.alinanova.tidalwatch.ui.common

import android.content.Context
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.words.loadOtherLanguage
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Which plural form is said: the one the language of the words has for the count. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class PluralsTest {
  private val app: Context = RuntimeEnvironment.getApplication()

  private fun lengths(vararg counts: Int) = counts.map {
    app.plural(R.plurals.history_length, it, it)
  }

  @Test
  fun `a language with more forms than English gets each of them`() {
    loadOtherLanguage()

    assertEquals(
        listOf("0 żwiele", "1 żjeden", "2 żkilka", "5 żwiele", "11 żwiele", "22 żkilka"),
        lengths(0, 1, 2, 5, 11, 22),
    )
  }

  // On a phone in a language the app does not ship, the words are English.

  @Test
  @Config(qualifiers = "ja-rJP")
  fun `English forms on a phone with fewer forms`() {
    assertEquals(listOf("0 days", "1 day", "2 days", "11 days"), lengths(0, 1, 2, 11))
  }

  @Test
  @Config(qualifiers = "ar-rEG")
  fun `English forms on a phone with more forms`() {
    // The digits are the phone's own.
    val counts = listOf(1, 2, 11, 100)
    val said = counts.map { app.plural(R.plurals.history_length, it, it) }

    assertEquals(
        counts.zip(listOf("day", "days", "days", "days")) { count, word ->
          String.format(app.resources.configuration.locales[0], "%d %s", count, word)
        },
        said,
    )
  }

  @Test
  @Config(qualifiers = "pl-rPL")
  fun `English forms on a phone whose whole numbers have no other form`() {
    assertEquals(listOf("0 days", "1 day", "2 days", "5 days"), lengths(0, 1, 2, 5))
  }

  @Test
  @Config(qualifiers = "fr-rFR")
  fun `English forms on a phone where nought counts as one`() {
    assertEquals(listOf("0 days", "1 day", "2 days"), lengths(0, 1, 2))
  }

  @Test
  fun `the sentences with a fixed number read as before`() {
    assertEquals("The PIN has at least 4 digits.", app.plural(R.plurals.lock_too_short, 4, 4))
    assertEquals(
        "Type 4 to 8 digits, then tap OK.",
        app.plural(R.plurals.app_lock_new_intro, 8, 4, 8),
    )
    assertEquals(
        "(maybe 1–1 days). Only a guess from what you have logged.",
        app.plural(R.plurals.status_ahead_sub, 1, "1", "1"),
    )
  }
}

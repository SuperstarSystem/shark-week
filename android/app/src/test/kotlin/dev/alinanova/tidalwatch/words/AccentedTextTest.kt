package dev.alinanova.tidalwatch.words

import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.model.DEFAULT_TIPS_MODEL
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_DEVICE
import dev.alinanova.tidalwatch.ui.theme.screenTexts
import java.time.DayOfWeek
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * No raw keys and no text written into the code: in the accented language a letter without an
 * accent did not come from the resources. A word slotted into a sentence is caught too, as every
 * word is looked at by itself.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(qualifiers = SCREENSHOT_DEVICE)
class AccentedTextTest(private val screen: Any) {
  private val shown = screen as PseudoScreen

  @get:Rule(order = 0)
  val phone =
      object : ExternalResource() {
        override fun before() {
          RuntimeEnvironment.setQualifiers(ACCENTED)
          RuntimeEnvironment.setQualifiers("+h${shown.longHeight}dp")
        }
      }

  @get:Rule(order = 1) val compose = createComposeRule()

  @Test
  fun `every word is the language's`() {
    compose.setContent { shown.content() }

    val plain =
        compose.screenTexts(shown.name).flatMap { (_, text) ->
          unaccented(text).map { "\"$it\" in \"$text\"" }
        }

    assertEquals(emptyList<String>(), plain)
  }

  /** The words of [text] that are neither accented nor left as they are on purpose. */
  private fun unaccented(text: String): List<String> {
    // The longest first, so that a short one does not break up a long one.
    val rest =
        notTranslated()
            .sortedByDescending { it.length }
            .fold(text) { left, own -> left.replace(own, " ") }
    val dates = dates()
    return PLAIN_WORD.findAll(rest)
        .map { it.value }
        .filterNot { it in PADDING || it in dates }
        .toList()
  }

  /**
   * What stays unaccented on purpose: the app's name, the user's own words and Claude's, model
   * names, and the lists of facts and messages, which Android's made-up languages leave in English.
   * Those come from resources all the same (FactsAndMessagesTest).
   */
  private fun notTranslated(): List<String> {
    val resources = RuntimeEnvironment.getApplication().resources
    val lists =
        R.array::class.java.fields.flatMap { field ->
          resources.getStringArray(field.getInt(null)).toList()
        }
    return NOT_THE_APPS_WORDS + lists + "Tidal Watch" + DEFAULT_TIPS_MODEL
  }

  /** The names of months and days, which the platform writes and not the app's resources. */
  private fun dates(): Set<String> {
    val locale = Locale.forLanguageTag("en-XA")
    return TextStyle.entries
        .flatMap { style ->
          Month.entries.map { it.getDisplayName(style, locale) } +
              DayOfWeek.entries.map { it.getDisplayName(style, locale) }
        }
        .toSet()
  }

  companion object {
    private val PLAIN_WORD = Regex("""(?<!\p{L})[A-Za-z]+(?!\p{L})""")

    /** What Android adds to make the words longer. Some are spelt its way. */
    private val PADDING =
        ("one two three four five six seven eight nine ten eleven twelve thirteen fourteen " +
                "fiveteen sixteen seventeen nineteen seveteen twenty")
            .split(" ")
            .toSet()

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    fun screens(): List<Any> = ALL_SCREENS
  }
}

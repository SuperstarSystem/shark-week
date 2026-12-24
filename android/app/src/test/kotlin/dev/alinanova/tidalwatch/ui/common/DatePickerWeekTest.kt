package dev.alinanova.tidalwatch.ui.common

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val DAY_NAMES =
    setOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

/** The date picker's weeks start on the same day as History's. */
@RunWith(RobolectricTestRunner::class)
class DatePickerWeekTest {
  @get:Rule val compose = createComposeRule()

  private fun pickerDays(): List<String> {
    val today = LocalDate.of(2024, 3, 20)
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) { DateField(today, Days(last = today), {}) }
    }
    compose.onNodeWithText("20", substring = true).performClick()
    return compose
        .onAllNodes(
            SemanticsMatcher("names a weekday") { node ->
              node.config.getOrNull(SemanticsProperties.ContentDescription)?.any {
                it in DAY_NAMES
              } == true
            }
        )
        .fetchSemanticsNodes()
        .flatMap { it.config[SemanticsProperties.ContentDescription] }
  }

  @Test
  @Config(qualifiers = "en-rUS-w411dp-h2000dp")
  fun `Sunday first`() = assertEquals("Sunday", pickerDays().first())

  @Test
  @Config(qualifiers = "en-rDE-w411dp-h2000dp")
  fun `Monday first`() = assertEquals("Monday", pickerDays().first())

  @Test
  @Config(qualifiers = "en-rEG-w411dp-h2000dp")
  fun `Saturday first`() = assertEquals("Saturday", pickerDays().first())
}

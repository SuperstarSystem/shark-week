package dev.alinanova.tidalwatch.ui.common

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The app ships English only, so the date picker's words are the app's own on a phone in a language
 * it does not ship: not the framework's or Material's, which would be German here.
 */
@RunWith(RobolectricTestRunner::class)
class DatePickerWordsTest {
  @get:Rule val compose = createComposeRule()

  @Test
  @Config(qualifiers = "de-rDE-w411dp-h2000dp")
  fun `the picker's title and buttons are English on a German phone`() {
    val today = LocalDate.of(2024, 3, 20)
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) { DateField(today, Days(last = today), {}) }
    }
    compose.onNodeWithText("20", substring = true).performClick()

    compose.onNodeWithText("Select date").assertExists()
    compose.onNodeWithText("OK").assertExists()
    compose.onNodeWithText("Cancel").assertExists()
    for (german in listOf("Abbrechen", "Datum auswählen", "Datum auswaehlen", "Ok")) {
      compose.onAllNodesWithText(german, ignoreCase = false).assertCountEquals(0)
    }
  }
}

package dev.alinanova.tidalwatch.ui.common

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** When the list to pick from says that it has been opened. */
@RunWith(RobolectricTestRunner::class)
class SelectFieldTest {
  @get:Rule val compose = createComposeRule()

  private var choices by mutableStateOf(listOf("One", "Two"))
  private var opened = 0

  private fun inMenu(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isPopup()))

  @Test
  fun `each opening by the user is told once, and nothing else is`() {
    val tester = StateRestorationTester(compose)
    tester.setContent {
      TidalTheme(ThemeName.CLASSIC) {
        SelectField("Label", choices, "One", { it }, {}, onOpen = { opened++ })
      }
    }
    compose.waitForIdle()
    assertEquals(0, opened)

    compose.onNodeWithText("Label").performClick()
    assertEquals(1, opened)

    // New choices arrive while the list is open, and then the phone is turned.
    choices = listOf("One", "Two", "Three")
    inMenu("Three").assertExists()
    tester.emulateSavedInstanceStateRestore()
    inMenu("Three").assertExists()
    assertEquals(1, opened)

    inMenu("Two").performClick()
    assertEquals(1, opened)
    compose.onNodeWithText("Label").performClick()
    assertEquals(2, opened)
  }
}

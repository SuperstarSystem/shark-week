package dev.alinanova.tidalwatch.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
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
    // The list does not come back open, and opening it again is the user's act.
    compose.onNode(isPopup()).assertDoesNotExist()
    assertEquals(1, opened)
    compose.onNodeWithText("Label").performClick()
    assertEquals(2, opened)

    inMenu("Two").performClick()
    assertEquals(2, opened)
    compose.onNodeWithText("Label").performClick()
    assertEquals(3, opened)
  }

  @Test
  fun `a note is a line at the top of the open list, and not a choice`() {
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) {
        SelectField("Label", choices, "One", { it }, {}, note = "Not loaded")
      }
    }
    compose.onNode(hasText("Not loaded")).assertDoesNotExist()
    compose.onNodeWithText("Label").performClick()

    inMenu("Not loaded").assertExists().assertHasNoClickAction()
    inMenu("One").assertHasClickAction()
  }

  @Test
  fun `the open list closes when its field is scrolled off the screen`() {
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) {
        Column(Modifier.height(200.dp).verticalScroll(rememberScrollState()).testTag("scroller")) {
          SelectField("Label", choices, "One", { it }, {})
          Spacer(Modifier.height(2000.dp))
        }
      }
    }
    compose.onNodeWithText("Label").performClick()
    compose.onNode(isPopup()).assertExists()

    compose.onNodeWithTag("scroller").performTouchInput { swipeUp(startY = bottom, endY = top) }
    compose.waitForIdle()

    compose.onNode(isPopup()).assertDoesNotExist()
  }
}

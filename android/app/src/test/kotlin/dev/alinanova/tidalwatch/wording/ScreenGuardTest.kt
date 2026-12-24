package dev.alinanova.tidalwatch.wording

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import dev.alinanova.tidalwatch.core.wording.ENGLISH
import dev.alinanova.tidalwatch.core.wording.NEVER_SHOW
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_DEVICE
import dev.alinanova.tidalwatch.ui.theme.captureGuarded
import java.io.File
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val WORD = NEVER_SHOW.getValue(ENGLISH).words.first()

/**
 * Proves that the scan of the screens can fail: each screen holds a listed word in one place. Its
 * picture, which nothing compares, goes to a folder of its own and never among the committed ones.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class ScreenGuardTest {
  @get:Rule(order = 0) val folder = TemporaryFolder()

  @get:Rule(order = 1) val compose = createComposeRule()

  private val picture
    get() = File(folder.root, "planted.png").absolutePath

  private fun assertNamesWordAndScreenshot(failure: AssertionError) {
    val message = failure.message.orEmpty()
    assertTrue(message, listOf("\"$WORD\"", "screenshot $picture").all { it in message })
  }

  private fun assertCaught(content: @Composable () -> Unit) {
    compose.setContent {
      Column {
        Text("shark week")
        content()
      }
    }

    val failure = assertThrows(AssertionError::class.java) { compose.captureGuarded(picture) }

    assertNamesWordAndScreenshot(failure)
  }

  private val spot = Modifier.size(48.dp)

  @Test fun `a word in a text is caught`() = assertCaught { Text("Your $WORD") }

  @Test fun `a word typed into a field is caught`() = assertCaught { BasicTextField(WORD, {}) }

  @Test
  fun `a word in a content description is caught`() = assertCaught {
    Box(spot.semantics { contentDescription = WORD })
  }

  @Test
  fun `a word in a state description is caught`() = assertCaught {
    Box(spot.semantics { stateDescription = WORD })
  }

  @Test
  fun `a word in a pane title is caught`() = assertCaught {
    Box(spot.semantics { paneTitle = WORD })
  }

  @Test fun `a word in an error is caught`() = assertCaught { Box(spot.semantics { error(WORD) }) }

  @Test
  fun `a word in the label of a click action is caught`() = assertCaught {
    Box(spot.clickable(onClickLabel = WORD) {})
  }

  @Test
  fun `a word in the label of a custom action is caught`() = assertCaught {
    Box(spot.semantics { customActions = listOf(CustomAccessibilityAction(WORD) { true }) })
  }

  // The merged tree leaves this one out, so only the unmerged reading finds it.
  @Test
  fun `a drawn word that a parent replaces for screen readers is caught`() = assertCaught {
    Box(Modifier.clearAndSetSemantics { contentDescription = "shark week" }) { Text(WORD) }
  }

  @Test
  fun `a word in a dialog is caught`() = assertCaught {
    AlertDialog(onDismissRequest = {}, confirmButton = {}, text = { Text(WORD) })
  }

  @OptIn(ExperimentalMaterial3Api::class)
  @Test
  fun `a word in a bottom sheet is caught`() = assertCaught {
    ModalBottomSheet(onDismissRequest = {}) { Text(WORD) }
  }

  @Test fun `a word in a popup is caught`() = assertCaught { Popup { Text(WORD) } }

  @Test
  fun `a word outside the pictured node is caught`() {
    compose.setContent {
      Column {
        Text("shark week")
        Text(WORD)
      }
    }

    val failure =
        assertThrows(AssertionError::class.java) {
          compose.captureGuarded(picture, compose.onNodeWithText("shark week"))
        }

    assertNamesWordAndScreenshot(failure)
  }

  @Test
  fun `a screen on which nothing is read fails`() {
    compose.setContent { Box(spot) }

    val failure =
        assertThrows(IllegalStateException::class.java) { compose.captureGuarded(picture) }

    assertTrue(failure.message, failure.message.orEmpty().contains("read no text"))
  }
}

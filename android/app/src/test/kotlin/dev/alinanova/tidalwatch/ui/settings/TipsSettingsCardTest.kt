package dev.alinanova.tidalwatch.ui.settings

import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.autofill.ContentDataType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.model.DEFAULT_TIPS_MODEL
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.log.NoCharacterWithCtrl
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val MARKER = "marker-not-a-key"
private const val LABEL = "Anthropic API key"
private const val PASTE = "Paste key here"
private const val SAVED = "Key saved (hidden)"
private const val ON_OPEN = "Get tips when I open the app (once a day)"

private val NO_KEY = TipsSettingsState(hasKey = false, onOpen = false, DEFAULT_TIPS_MODEL)

/** The "Tips from Claude" card: what it shows, what it sends and what it keeps to itself. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp", shadows = [NoCharacterWithCtrl::class])
class TipsSettingsCardTest {
  @get:Rule val compose = createComposeRule()

  private var state by mutableStateOf(NO_KEY)
  private val saved = mutableListOf<String>()
  private val events = mutableListOf<TipsSettingsEvent>()
  private lateinit var view: View
  private lateinit var registry: SaveableStateRegistry

  private val content: @androidx.compose.runtime.Composable () -> Unit = {
    view = LocalView.current
    registry = LocalSaveableStateRegistry.current!!
    TidalTheme(ThemeName.CLASSIC) { TipsSettingsCard(state, { saved += it }, { events += it }) }
  }

  private fun show(first: TipsSettingsState = NO_KEY) {
    state = first
    compose.setContent(content)
  }

  private fun node(text: String) = compose.onNodeWithText(text)

  private fun field() = compose.onNode(hasSetTextAction())

  /** Everything any node says, in both trees. */
  private fun allSemantics() =
      listOf(false, true).flatMap { unmerged ->
        compose
            .onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = unmerged)
            .fetchSemanticsNodes()
            .flatMap { node -> node.config.map { "${it.key.name}=${it.value}" } }
      }

  @Test
  fun `without a key there is no switch and nothing to remove`() {
    show()

    node("Tips from Claude (optional)").assertExists()
    node(LABEL).assertExists()
    compose.onNodeWithText(PASTE, useUnmergedTree = true).assertExists()
    node("Save key").assertIsEnabled()
    node("Remove key").assertIsNotEnabled()
    node(ON_OPEN).assertDoesNotExist()
    node("Model").assertExists()
    node("Best (Claude Opus 5.5)").assertExists()
  }

  @Test
  fun `with a key the hint says it is saved and the switch is there`() {
    show(NO_KEY.copy(hasKey = true))

    compose.onNodeWithText(SAVED, useUnmergedTree = true).assertExists()
    node("Remove key").assertIsEnabled().performClick()
    node(ON_OPEN).performClick()

    assertEquals(
        listOf(TipsSettingsEvent.RemoveKeyTapped, TipsSettingsEvent.OnOpenSet(true)),
        events,
    )
  }

  @Test
  fun `the three models are offered in the web app's order`() {
    show()

    node("Model").performClick()
    val choices =
        compose
            .onAllNodes(hasClickAction() and hasAnyAncestor(isPopup()))
            .fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.Text].joinToString { text -> text.text } }
    assertEquals(
        listOf(
            "Best (Claude Opus 5.5)",
            "Middle (Claude Sonnet 5.5)",
            "Cheapest (Claude Haiku 5.5)",
        ),
        choices,
    )
    compose.onNode(hasText(choices[0]) and hasAnyAncestor(isPopup())).assertIsSelected()
    compose.onNode(hasText(choices[2]) and hasAnyAncestor(isPopup())).performClick()

    assertEquals(
        listOf<TipsSettingsEvent>(TipsSettingsEvent.ModelPicked("claude-haiku-5-5")),
        events,
    )
  }

  @Test
  fun `a stored model that is none of the three is shown and offered by its id`() {
    show(NO_KEY.copy(model = "claude-next-9"))

    node("claude-next-9").performClick()

    compose.onNode(hasText("claude-next-9") and hasAnyAncestor(isPopup())).assertIsSelected()
    compose.onNode(hasText("Best (Claude Opus 5.5)") and hasAnyAncestor(isPopup())).assertExists()
  }

  @Test
  fun `Save key and the keyboard's Done hand the key over and empty the field`() {
    show()

    field().performTextInput(MARKER)
    node("Save key").performClick()
    state = state.copy(hasKey = true)
    compose.onNodeWithText(SAVED, useUnmergedTree = true).assertExists()
    node("Save key").performClick()
    field().performTextInput("second")
    field().performImeAction()
    node("Save key").performClick()

    assertEquals(listOf(MARKER, "second"), saved)
    assertTrue(events.isEmpty())
  }

  @Test
  fun `an empty or blank field saves nothing`() {
    show()

    node("Save key").performClick()
    field().performTextInput("   ")
    node("Save key").performClick()
    field().performImeAction()

    assertEquals(emptyList<String>(), saved)
  }

  @Test
  fun `Remove key empties the field`() {
    show(NO_KEY.copy(hasKey = true))

    field().performTextInput(MARKER)
    node("Remove key").performClick()
    node("Save key").performClick()

    assertEquals(emptyList<String>(), saved)
  }

  @Test
  @OptIn(ExperimentalTestApi::class)
  fun `undo does not bring a saved or removed key back`() {
    show(NO_KEY.copy(hasKey = true))
    for (button in listOf("Save key", "Remove key")) {
      saved.clear()
      field().performTextInput(MARKER)
      node(button).performClick()
      saved.clear()

      field().performClick()
      field().performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.Z) } }
      node("Save key").performClick()

      assertEquals(button, emptyList<String>(), saved)
    }
  }

  @Test
  fun `the typed key is not read out, copied or cut`() {
    show()

    field().performTextInput(MARKER)
    compose.waitForIdle()

    assertEquals(emptyList<String>(), allSemantics().filter { MARKER in it })
    val config = field().fetchSemanticsNode().config
    assertTrue(SemanticsProperties.Password in config)
    assertTrue(SemanticsActions.CopyText !in config)
    assertTrue(SemanticsActions.CutText !in config)
    // Every character is a dot, the last typed one too.
    assertEquals("•".repeat(MARKER.length), config[SemanticsProperties.EditableText].text)
  }

  @Test
  fun `what is typed is not in saved state and does not survive a rotation`() {
    val tester = StateRestorationTester(compose)
    tester.setContent(content)
    field().performTextInput(MARKER)
    compose.waitForIdle()

    val bundle = compose.runOnIdle { registry.performSave().toString() }
    assertFalse(bundle, MARKER in bundle)

    tester.emulateSavedInstanceStateRestore()
    node("Save key").performClick()

    assertEquals(emptyList<String>(), saved)
  }

  @Test
  fun `no password manager or autofill is offered the field`() {
    show()

    val config = field().fetchSemanticsNode().config
    assertEquals(ContentDataType.None, config[SemanticsProperties.ContentDataType])
    assertEquals("", config[SemanticsProperties.InputText].text)
    compose.runOnIdle {
      assertEquals(
          View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS,
          (view.parent as View).importantForAutofill,
      )
    }
  }

  @Test
  fun `the keyboard is asked for a password field and not to learn`() {
    show()

    field().performClick()
    compose.waitForIdle()
    val info = EditorInfo()
    compose.runOnIdle { view.onCreateInputConnection(info) }

    assertEquals(
        EditorInfo.TYPE_TEXT_VARIATION_PASSWORD,
        info.inputType and EditorInfo.TYPE_MASK_VARIATION,
    )
    assertEquals(0, info.inputType and EditorInfo.TYPE_TEXT_FLAG_AUTO_CORRECT)
    assertNotEquals(0, info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)
  }

  @Test
  @Config(qualifiers = "en-rUS-w360dp-h2000dp")
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun `every target is 48dp on a narrow phone`() {
    show(NO_KEY.copy(hasKey = true))

    val targets = compose.onAllNodes(hasClickAction() or hasSetTextAction()).fetchSemanticsNodes()
    // The field, the two buttons, the switch and the model.
    assertEquals(5, targets.size)
    val least = with(compose.density) { 48.dp.roundToPx() }
    for (target in targets) {
      val size = target.boundsInRoot.size
      assertTrue(size.toString(), size.width >= least && size.height >= least)
    }
  }
}

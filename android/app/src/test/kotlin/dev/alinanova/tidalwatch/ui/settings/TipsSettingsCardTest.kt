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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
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
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.model.DEFAULT_TIPS_MODEL
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.tips.ModelChoice
import dev.alinanova.tidalwatch.core.tips.ModelsSentence
import dev.alinanova.tidalwatch.ui.log.NoCharacterWithCtrl
import dev.alinanova.tidalwatch.ui.theme.LARGEST_FONT
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val MARKER = "marker-not-a-key"
private const val LABEL = "Anthropic API key"
private const val PASTE = "Paste key here"
private const val SAVED = "Key saved (hidden)"
private const val ON_OPEN = "Get tips when I open the app (once a day)"

private const val NOT_LOADED = "The list of models could not be loaded."
private const val WRONG_KEY = "That key is not working."

private val NO_KEY =
    TipsSettingsState(hasKey = false, onOpen = false, TipsModelLists.of(emptyList()))
private val WITH_LIST = TipsSettingsState(hasKey = true, onOpen = false, TipsModelLists.of())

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
    // With no list yet the stored model stands alone, under its id and not marked.
    node(DEFAULT_TIPS_MODEL).assertExists()
    node(NOT_LOADED).assertDoesNotExist()
    node(WRONG_KEY).assertDoesNotExist()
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

  private fun inMenu(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isPopup()))

  private fun menu() =
      compose.onAllNodes(hasClickAction() and hasAnyAncestor(isPopup())).fetchSemanticsNodes().map {
        it.config[SemanticsProperties.Text].joinToString { text -> text.text }
      }

  private fun isAnnounced(text: String) =
      assertEquals(
          LiveRegionMode.Polite,
          node(text).fetchSemanticsNode().config[SemanticsProperties.LiveRegion],
      )

  @Test
  fun `the listed models are offered by their names, and picking one gives its id`() {
    show(WITH_LIST)

    node("Claude Opus 5.5").assertExists()
    node("Model").performClick()

    assertEquals(TipsModelLists.list.map { it.name }, menu())
    inMenu("Claude Opus 5.5").assertIsSelected()
    inMenu("Claude Haiku 5.5").performClick()

    assertEquals(
        listOf(
            TipsSettingsEvent.ModelChooserOpened,
            TipsSettingsEvent.ModelPicked("claude-haiku-5-5"),
        ),
        events,
    )
    compose.onNode(isPopup()).assertDoesNotExist()
  }

  @Test
  fun `a stored model that is not listed is marked, in the field and in the menu`() {
    show(WITH_LIST.copy(models = TipsModelLists.unlisted))
    val marked = "claude-sonnet-4-6 (no longer listed)"

    node(marked).assertExists()
    node("Model").performClick()

    assertEquals(listOf(marked) + TipsModelLists.list.map { it.name }, menu())
    inMenu(marked).assertIsSelected()
  }

  @Test
  @Config(qualifiers = "en-rUS-w360dp-h2000dp")
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun `long names in the menu are not cut off, and every one can be scrolled to`() {
    RuntimeEnvironment.setFontScale(LARGEST_FONT)
    val many =
        TipsModelLists.longName + List(40) { ModelChoice("claude-old-$it", "Claude Old $it") }
    show(WITH_LIST.copy(models = TipsModelLists.of(many)))
    node("Model").performClick()

    for (model in many) {
      val item = inMenu(model.name).performScrollTo().assertIsDisplayed()
      val layouts = mutableListOf<TextLayoutResult>()
      item.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
      // Not hasVisualOverflow: the layout that is asked for measures a short line as wide as it may
      // be, so it says a name that fits has overflowed.
      val layout = layouts.single()
      assertFalse(model.name, layout.didOverflowHeight)
      assertEquals(
          model.name.length,
          layout.getLineEnd(layout.lineCount - 1, visibleEnd = true),
      )
      assertFalse(model.name, layout.isLineEllipsized(layout.lineCount - 1))
    }
  }

  @Test
  fun `opening the chooser is told, with and without a key`() {
    show()
    node("Model").performClick()
    inMenu(DEFAULT_TIPS_MODEL).performClick()
    state = WITH_LIST
    node("Model").performClick()

    assertEquals(2, events.count { it == TipsSettingsEvent.ModelChooserOpened })
  }

  @Test
  fun `a list that could not be loaded is said under the chooser, and announced`() {
    val models = TipsModelLists.of(emptyList(), sentence = ModelsSentence.NOT_LOADED)
    show(WITH_LIST.copy(models = models))

    node(WRONG_KEY).assertDoesNotExist()
    isAnnounced(NOT_LOADED)
    assertTrue(top(NOT_LOADED) >= node("Model").fetchSemanticsNode().boundsInRoot.bottom)
  }

  @Test
  fun `the open chooser says the list is missing as a line in itself, which it does not cover`() {
    val models = TipsModelLists.of(emptyList(), sentence = ModelsSentence.NOT_LOADED)
    show(WITH_LIST.copy(models = models))

    node("Model").performClick()

    inMenu(NOT_LOADED).assertExists().assertIsDisplayed()
    assertEquals(
        1,
        compose
            .onAllNodes(hasText(NOT_LOADED) and !hasAnyAncestor(isPopup()))
            .fetchSemanticsNodes()
            .size,
    )
  }

  @Test
  fun `a refused key is said under the key's field, and announced`() {
    show(WITH_LIST.copy(models = TipsModelLists.of(sentence = ModelsSentence.WRONG_KEY)))

    node(NOT_LOADED).assertDoesNotExist()
    isAnnounced(WRONG_KEY)
    assertTrue(top(WRONG_KEY) >= field().fetchSemanticsNode().boundsInRoot.bottom)
    assertTrue(top(WRONG_KEY) < top("Save key"))
  }

  private fun top(text: String) = node(text).fetchSemanticsNode().boundsInRoot.top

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

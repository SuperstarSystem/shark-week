package dev.alinanova.tidalwatch.ui.home

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.tips.TipsSentence
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val EMPTY = TipsCardState(true, includeNotes = false, busy = false, "", null)

/** What the Tips card says to a screen reader, and what its taps do. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp")
class TipsCardTest {
  @get:Rule val compose = createComposeRule()

  private var state by mutableStateOf(EMPTY)
  private var asked = 0
  private val notes = mutableListOf<Boolean>()

  private fun show(first: TipsCardState = EMPTY) {
    state = first
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) { TipsCard(state, { asked++ }, { notes += it }) }
    }
  }

  private fun node(text: String) = compose.onNodeWithText(text)

  @Test
  fun `without a key there is no card`() {
    show(EMPTY.copy(shown = false, tips = "Rest.", sentence = TipsSentence.BUSY))

    node("Tips").assertDoesNotExist()
    node("Get tips").assertDoesNotExist()
    node("Include my notes").assertDoesNotExist()
    node("Rest.").assertDoesNotExist()
  }

  @Test
  fun `before asking there is the box and Get tips`() {
    show()

    node("Tips").assertExists()
    node("Include my notes").assertIsOff()
    node("Get tips").assertIsEnabled().performClick()
    node("More tips").assertDoesNotExist()

    assertEquals(1, asked)
  }

  @Test
  fun `while asking the button says Thinking and cannot be tapped`() {
    show(EMPTY.copy(busy = true, tips = "Rest."))

    node("Thinking...").assertIsNotEnabled()
    node("More tips").assertDoesNotExist()
    node("Rest.").assertExists()
  }

  @Test
  fun `with tips the button says More tips, and they are plain text`() {
    val words = "**Rest** <b>now</b> https://example.com"
    show(EMPTY.copy(tips = words))

    node("More tips").assertIsEnabled()
    val config = node(words).fetchSemanticsNode().config
    assertEquals(LiveRegionMode.Polite, config[SemanticsProperties.LiveRegion])
    assertTrue(SemanticsActions.OnClick !in config)
    assertTrue(SemanticsActions.SetSelection !in config)
    assertTrue(
        config[SemanticsProperties.Text].single().getLinkAnnotations(0, words.length).isEmpty()
    )
  }

  @Test
  fun `each sentence has the web app's words, said by itself`() {
    val words =
        mapOf(
            TipsSentence.WRONG_KEY to "That key is not working. Check it in Settings.",
            TipsSentence.BUSY to "Claude is busy right now. Try again in a little while.",
            TipsSentence.WENT_WRONG to "Something went wrong. Try again later.",
            TipsSentence.NO_TIPS to "Couldn't get tips this time.",
            // The app's own: the web app never says a model is gone.
            TipsSentence.NO_SUCH_MODEL to
                "That model is no longer available. Pick another in Settings.",
            TipsSentence.NOT_REACHED to
                "Could not reach Claude. Check your connection and try again.",
            TipsSentence.OPENING_FAILED to
                "Today's tips could not be fetched. You can tap Get tips to try again.",
            TipsSentence.WAITING_FOR_CONNECTION to "Today's tips will wait until you are online.",
        )
    assertEquals(TipsSentence.entries.toSet(), words.keys)
    show()

    for ((sentence, text) in words) {
      state = EMPTY.copy(sentence = sentence)
      compose.waitForIdle()

      val config = node(text).fetchSemanticsNode().config
      assertEquals(LiveRegionMode.Polite, config[SemanticsProperties.LiveRegion])
    }
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun `the box and its words are one checkbox of at least 48dp`() {
    show()

    val box = compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
    box.performClick()
    state = state.copy(includeNotes = true)
    compose.waitForIdle()
    box.assertIsOn()
    node("Include my notes").performClick()

    assertEquals(listOf(true, false), notes)
    val least = with(compose.density) { 48.dp.roundToPx() }
    for (target in compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()) {
      val size = target.boundsInRoot.size
      assertTrue(size.toString(), size.width >= least && size.height >= least)
    }
  }

  @Test
  fun `Home draws its tips between the quick card and the shark fact`() {
    val home = homeStateOf(HomeHistories.none)
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) { HomeScreen(home, {}, tips = { Text("HERE") }) }
    }

    fun top(text: String) =
        compose.onNodeWithText(text, substring = true).fetchSemanticsNode().boundsInRoot.top
    assertTrue(top("How's today?") < top("HERE"))
    assertTrue(top("HERE") < top("Shark fact:"))
  }
}

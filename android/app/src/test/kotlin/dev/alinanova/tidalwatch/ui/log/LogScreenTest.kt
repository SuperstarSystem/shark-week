package dev.alinanova.tidalwatch.ui.log

import android.graphics.Insets
import android.view.View
import android.view.WindowInsets
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.common.StartedQuestion
import dev.alinanova.tidalwatch.ui.shell.AppShell
import dev.alinanova.tidalwatch.ui.shell.ShellLook
import dev.alinanova.tidalwatch.ui.shell.Tab
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_DEVICE
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val ADD_FIELD = "Add your own"
private const val NOTE_FIELD = "Note"

/** What Log says to a screen reader, what it sends, and what its fields keep. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp")
class LogScreenTest {
  @get:Rule val compose = createComposeRule()

  private val events = mutableListOf<LogEvent>()
  private var state by mutableStateOf(LogStates.empty)

  private fun show(initial: LogState = LogStates.empty) {
    state = initial
    compose.setContent { TidalTheme(ThemeName.CLASSIC) { LogScreen(state, { events += it }) } }
  }

  private fun node(text: String) = compose.onNodeWithText(text)

  private fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label))

  private fun textOf(label: String) =
      field(label).fetchSemanticsNode().config[SemanticsProperties.EditableText].text

  @Test
  fun `each field is read with its label and its hint`() {
    show()

    field(ADD_FIELD).assertTextContains("e.g. sore knees")
    field(NOTE_FIELD).assertTextContains("Anything you want to remember")
    compose.onNode(hasText("Day") and hasText("Wed, Mar 20")).assertExists()
    node("Saved on this phone as you go.").assertExists()
  }

  @Test
  fun `chips say whether they are selected, and their taps carry the day`() {
    show(LogStates.typical.copy(day = LOG_TODAY.minusDays(1)))

    node("medium").assertIsSelected()
    node("light").assertIsNotSelected()
    node("cramps").assertIsSelected()
    node("headache").assertIsNotSelected()
    node("heavy").performClick()
    node("headache").performClick()

    assertEquals(
        listOf(
            LogEvent.FlowTapped(LOG_TODAY.minusDays(1), FlowLevel.HEAVY),
            LogEvent.SymptomTapped(LOG_TODAY.minusDays(1), "headache"),
        ),
        events,
    )
  }

  @Test
  fun `Add and the keyboard's Done both add and empty the field`() {
    show()

    field(ADD_FIELD).performTextInput(" sore knees ")
    node("Add").performClick()
    assertEquals("", textOf(ADD_FIELD))
    field(ADD_FIELD).performTextInput("cold feet")
    field(ADD_FIELD).performImeAction()
    assertEquals("", textOf(ADD_FIELD))

    assertEquals(
        listOf(
            LogEvent.SymptomAdded(LOG_TODAY, " sore knees "),
            LogEvent.SymptomAdded(LOG_TODAY, "cold feet"),
        ),
        events,
    )
  }

  @Test
  fun `spaces alone add nothing`() {
    show()

    field(ADD_FIELD).performTextInput("  ")
    node("Add").performClick()

    assertEquals("  ", textOf(ADD_FIELD))
    assertEquals(emptyList<LogEvent>(), events)
  }

  @Test
  fun `what is typed under Add your own comes back after a restore`() {
    val restoration = StateRestorationTester(compose)
    restoration.setContent {
      TidalTheme(ThemeName.CLASSIC) { LogScreen(LogStates.empty, {}) }
    }
    field(ADD_FIELD).performTextInput("sore kn")

    restoration.emulateSavedInstanceStateRestore()

    assertEquals("sore kn", textOf(ADD_FIELD))
  }

  @Test
  fun `each change to the note is sent with its day`() {
    show()

    field(NOTE_FIELD).performTextInput("tea")
    field(NOTE_FIELD).performTextReplacement("")

    assertEquals(
        listOf(LogEvent.NoteTyped(LOG_TODAY, "tea"), LogEvent.NoteTyped(LOG_TODAY, "")),
        events,
    )
  }

  @Test
  fun `what comes back does not replace what is being typed`() {
    show()

    field(NOTE_FIELD).performTextInput("tea")
    state = state.copy(note = "te")
    compose.waitForIdle()

    assertEquals("tea", textOf(NOTE_FIELD))
  }

  @Test
  fun `a changed note shows when nobody is typing, and always with a new day`() {
    show(LogStates.typical)

    state = state.copy(note = "changed")
    compose.waitForIdle()
    assertEquals("changed", textOf(NOTE_FIELD))

    field(NOTE_FIELD).performTextInput("x")
    state = state.copy(day = LOG_TODAY.minusDays(1), note = "the day before")
    compose.waitForIdle()
    assertEquals("the day before", textOf(NOTE_FIELD))
    // Taking it over is no typing.
    assertEquals(1, events.filterIsInstance<LogEvent.NoteTyped>().size)
  }

  @Test
  fun `leaving the note field saves it`() {
    show()

    field(NOTE_FIELD).performTextInput("tea")
    field(ADD_FIELD).performClick()

    assertEquals(LogEvent.NoteLeft, events.last())
  }

  @Test
  fun `leaving the screen saves the note`() {
    var there by mutableStateOf(true)
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) { if (there) LogScreen(LogStates.empty, { events += it }) }
    }

    there = false
    compose.waitForIdle()

    assertEquals(listOf<LogEvent>(LogEvent.NoteLeft), events)
  }

  @Test
  fun `the app stopping saves the note`() {
    // An activity of the test's own, which it can stop.
    val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
    activity.get().setContent {
      TidalTheme(ThemeName.CLASSIC) { LogScreen(LogStates.empty, { events += it }) }
    }
    compose.waitForIdle()

    activity.pause().stop()
    compose.waitForIdle()

    assertEquals(listOf<LogEvent>(LogEvent.NoteLeft), events)
  }

  @Test
  fun `the question's answers are sent`() {
    val question = StartedQuestion(LOG_TODAY, LOG_TODAY.minusDays(1), FlowLevel.LIGHT)
    show(LogStates.empty.copy(question = question))

    node("Did shark week start? 🦈").assertExists()
    node("Yes, it started").performClick()
    node("Not yet").performClick()

    assertEquals(
        listOf<LogEvent>(
            LogEvent.StartedAnswered(question, LOG_TODAY.minusDays(1)),
            LogEvent.StartedAnswered(question, null),
        ),
        events,
    )
  }

  @Test
  @Config(qualifiers = SCREENSHOT_DEVICE)
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun `coming to Log again starts at the top`() {
    var tab by mutableStateOf(Tab.LOG)
    compose.setContent {
      AppShell(ShellLook(ThemeName.CLASSIC, tide = false, tideLevel = 0.0), tab, {}, 0) {
        if (it == Tab.LOG) LogScreen(LogStates.busy, {})
      }
    }
    node("Saved on this phone as you go.").performScrollTo()
    assertTrue(scrolled() > 0f)

    tab = Tab.HOME
    compose.waitForIdle()
    tab = Tab.LOG
    compose.waitForIdle()

    assertEquals(0f, scrolled())
  }

  /** With the keyboard up, faked here: the note stays in sight as it grows. */
  @Test
  @Config(qualifiers = SCREENSHOT_DEVICE)
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun `the note stays above the keyboard as it grows`() {
    lateinit var view: View
    compose.setContent {
      view = LocalView.current
      AppShell(ShellLook(ThemeName.CLASSIC, tide = false, tideLevel = 0.0), Tab.LOG, {}, 0) {
        LogScreen(LogStates.typical, {})
      }
    }
    val bar = node("Home").fetchSemanticsNode().boundsInRoot
    field(NOTE_FIELD).performScrollTo().performClick()
    val keyboard = view.height * 2 / 5
    compose.runOnUiThread {
      view.dispatchApplyWindowInsets(
          WindowInsets.Builder()
              .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, keyboard))
              .setVisible(WindowInsets.Type.ime(), true)
              .build()
      )
    }
    compose.waitForIdle()

    repeat(6) { field(NOTE_FIELD).performTextInput("\nanother line") }
    compose.waitForIdle()

    val note = field(NOTE_FIELD).fetchSemanticsNode()
    // The end of the text, which is inside the field's padding.
    val padding = with(note.layoutInfo.density) { 12.dp.toPx() }
    val bottom = note.positionInRoot.y + note.size.height - padding
    // Within the pixel that rounding takes.
    assertTrue("$bottom under ${view.height - keyboard}", bottom <= view.height - keyboard + 1)
    assertEquals(bar, node("Home").fetchSemanticsNode().boundsInRoot)
  }

  private fun scrolled() =
      compose
          .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
          .fetchSemanticsNode()
          .config[SemanticsProperties.VerticalScrollAxisRange]
          .value()
}

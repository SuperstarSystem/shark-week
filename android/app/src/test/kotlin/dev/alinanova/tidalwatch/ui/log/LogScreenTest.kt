package dev.alinanova.tidalwatch.ui.log

import android.graphics.Insets
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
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
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.common.StartedQuestion
import dev.alinanova.tidalwatch.ui.shell.AppShell
import dev.alinanova.tidalwatch.ui.shell.ShellLook
import dev.alinanova.tidalwatch.ui.shell.Tab
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_DEVICE
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadows.ShadowInputEvent

/**
 * As on a phone, where a key with Ctrl gives no character. Robolectric gives the letter, which the
 * field would type instead of taking Ctrl+Z for undo.
 */
@Implements(KeyEvent::class)
class NoCharacterWithCtrl : ShadowInputEvent() {
  @RealObject private lateinit var event: KeyEvent

  @Implementation
  fun getUnicodeChar(): Int = if (event.isCtrlPressed) 0 else event.getUnicodeChar(event.metaState)
}

private const val ADD_FIELD = "Add your own"
private const val NOTE_FIELD = "Note"
private const val SAVED_LINE = "Saved on this phone as you go."

/** What Log says to a screen reader, what it sends, and what its fields keep. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp", shadows = [NoCharacterWithCtrl::class])
class LogScreenTest {
  @get:Rule val compose = createComposeRule()

  private val events = mutableListOf<LogEvent>()
  private var state by mutableStateOf(LogStates.empty)

  private fun show(initial: LogState = LogStates.empty) {
    state = initial
    compose.setContent { TidalTheme(ThemeName.CLASSIC) { LogScreen(state, { events += it }, {}) } }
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
  fun `a note that was not kept is announced, and nothing says that it was saved`() {
    show(LogStates.unkept)

    node("That could not be saved. Your phone may be out of space.")
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    node("Saved on this phone as you go.").assertDoesNotExist()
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

  private fun addBounds() =
      field(ADD_FIELD).fetchSemanticsNode().boundsInRoot to
          node("Add").fetchSemanticsNode().boundsInRoot

  @Test
  fun `Add stands beside its field when both fit`() {
    show()

    val (own, add) = addBounds()

    assertTrue("$add beside $own", add.left > own.right && add.bottom == own.bottom)
  }

  @Test
  @Config(fontScale = 2f)
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun `Add goes under its field, as wide as it, when the hint would not fit beside it`() {
    show()

    val (own, add) = addBounds()

    assertTrue("$add under $own", add.top >= own.bottom)
    assertEquals(own.width, add.width)
  }

  @Test
  fun `what is typed under Add your own comes back after a restore`() {
    val restoration = StateRestorationTester(compose)
    restoration.setContent {
      TidalTheme(ThemeName.CLASSIC) { LogScreen(LogStates.empty, {}, {}) }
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
    compose.waitForIdle()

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
  fun `a note forgotten while its field is focused shows the stored note, and typing goes on from it`() {
    show(LogStates.typical.copy(note = "stored"))
    field(NOTE_FIELD).performTextInput(" and more")
    state = state.copy(note = "stored", noteResets = 1)
    compose.waitForIdle()
    assertEquals("stored", textOf(NOTE_FIELD))

    field(NOTE_FIELD).performTextInput("!")
    assertEquals("stored!", textOf(NOTE_FIELD))
    assertEquals(LogEvent.NoteTyped(LOG_TODAY, "stored!"), typed().last())
    // Taking it over is no typing.
    assertEquals(listOf("stored and more", "stored!"), typed().map { it.text })
  }

  @Test
  fun `a stored note that comes after the forgetting is taken too`() {
    show(LogStates.empty)
    field(NOTE_FIELD).performTextInput("typed")
    state = state.copy(note = "", noteResets = 1)
    compose.waitForIdle()
    assertEquals("", textOf(NOTE_FIELD))

    state = state.copy(note = "loaded")
    compose.waitForIdle()
    assertEquals("loaded", textOf(NOTE_FIELD))

    // Once typing goes on, the field is its own again.
    field(NOTE_FIELD).performTextInput("!")
    state = state.copy(note = "other")
    compose.waitForIdle()
    assertEquals("loaded!", textOf(NOTE_FIELD))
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

  private fun undo() {
    field(NOTE_FIELD).performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.Z) } }
    compose.waitForIdle()
  }

  private fun typed() = events.filterIsInstance<LogEvent.NoteTyped>()

  @Test
  fun `undo is sent like typing`() {
    show()

    field(NOTE_FIELD).performTextInput("tea")
    undo()

    assertEquals("", textOf(NOTE_FIELD))
    assertEquals(LogEvent.NoteTyped(LOG_TODAY, ""), typed().last())
  }

  @Test
  fun `undo after the day changes does not bring back the other day's text`() {
    show()
    field(NOTE_FIELD).performTextInput("tea")

    state = state.copy(day = LOG_TODAY.minusDays(1), note = "the day before")
    compose.waitForIdle()
    undo()

    assertEquals("the day before", textOf(NOTE_FIELD))
    assertEquals(listOf(LogEvent.NoteTyped(LOG_TODAY, "tea")), typed())
  }

  @Test
  fun `a stored note taken over is not typing, and there is nothing to undo`() {
    show()

    state = state.copy(note = "stored")
    compose.waitForIdle()
    field(NOTE_FIELD).performClick()
    undo()

    assertEquals("stored", textOf(NOTE_FIELD))
    assertEquals(emptyList<LogEvent.NoteTyped>(), typed())
  }

  @Test
  fun `what is typed right before the day changes stays with its day`() {
    show()
    val set = field(NOTE_FIELD).fetchSemanticsNode().config[SemanticsActions.SetText]

    // Both before the next frame.
    compose.runOnUiThread {
      check(set.action!!.invoke(AnnotatedString("tea")))
      state = state.copy(day = LOG_TODAY.minusDays(1), note = "the day before")
    }
    compose.waitForIdle()

    assertEquals(listOf(LogEvent.NoteTyped(LOG_TODAY, "tea")), typed())
  }

  @Test
  fun `the note field stops at the longest note`() {
    show()
    field(NOTE_FIELD).performTextReplacement("a".repeat(9_999))

    field(NOTE_FIELD).performTextInput("bc")
    compose.waitForIdle()
    val full = "a".repeat(9_999) + "b"
    assertEquals(full, textOf(NOTE_FIELD))
    val sent = typed().size

    field(NOTE_FIELD).performTextInput("d")
    compose.waitForIdle()
    assertEquals(full, textOf(NOTE_FIELD))
    assertEquals(sent, typed().size)
    assertEquals(
        10_000,
        field(NOTE_FIELD).fetchSemanticsNode().config[SemanticsProperties.MaxTextLength],
    )
  }

  @Test
  fun `of a paste only what fits goes in, where it was put, with the cursor after it`() {
    show()
    field(NOTE_FIELD).performTextReplacement("a".repeat(9_997))
    field(NOTE_FIELD).performTextInputSelection(TextRange(1))

    // The wave is two units, and only one of them would still fit.
    field(NOTE_FIELD).performTextInput("12🌊34")
    compose.waitForIdle()

    assertEquals("a12" + "a".repeat(9_996), textOf(NOTE_FIELD))
    val cursor =
        field(NOTE_FIELD).fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
    assertEquals(TextRange(3), cursor)
  }

  @Test
  fun `a longer stored note is all there, and looking at it sends nothing`() {
    val long = "a".repeat(10_005)
    show(LogStates.empty.copy(note = long))

    field(NOTE_FIELD).performClick()
    field(ADD_FIELD).performClick()
    compose.waitForIdle()

    assertEquals(long, textOf(NOTE_FIELD))
    assertEquals(emptyList<LogEvent.NoteTyped>(), typed())
  }

  @Test
  fun `changing a longer stored note cuts it, and undo does not bring the rest back`() {
    show(LogStates.empty.copy(note = "a".repeat(10_005)))
    field(NOTE_FIELD).performTextInputSelection(TextRange(0))

    field(NOTE_FIELD).performTextInput("b")
    compose.waitForIdle()
    val cut = "b" + "a".repeat(9_999)
    assertEquals(cut, textOf(NOTE_FIELD))
    assertEquals(LogEvent.NoteTyped(LOG_TODAY, cut), typed().last())

    undo()

    assertTrue(textOf(NOTE_FIELD).length <= 10_000)
    assertEquals(LogEvent.NoteTyped(LOG_TODAY, textOf(NOTE_FIELD)), typed().last())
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
      TidalTheme(ThemeName.CLASSIC) { if (there) LogScreen(LogStates.empty, { events += it }, {}) }
    }

    there = false
    compose.waitForIdle()

    assertEquals(listOf<LogEvent>(LogEvent.NoteLeft), events)
  }

  @Test
  fun `the note field says which day it shows, and when it goes`() {
    var there by mutableStateOf(true)
    val days = mutableListOf<LocalDate?>()
    state = LogStates.empty
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) { if (there) LogScreen(state, {}, { days += it }) }
    }
    compose.waitForIdle()

    state = LogStates.empty.copy(day = LOG_TODAY.minusDays(1))
    compose.waitForIdle()
    there = false
    compose.waitForIdle()

    assertEquals(listOf(LOG_TODAY, null, LOG_TODAY.minusDays(1), null), days)
  }

  @Test
  fun `the note's day is on screen only while the line under the note can be seen`() {
    var height by mutableStateOf(300.dp)
    val days = mutableListOf<LocalDate?>()
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) {
        LogScreen(LogStates.empty, {}, { days += it }, Modifier.height(height))
      }
    }
    compose.waitForIdle()
    assertNull(days.lastOrNull())

    node(SAVED_LINE).performScrollTo()
    compose.waitForIdle()
    assertEquals(LOG_TODAY, days.lastOrNull())

    // All of the screen fits, from its top.
    height = 2000.dp
    compose.waitForIdle()
    assertEquals(LOG_TODAY, days.lastOrNull())

    // Less room, with no scrolling: the line is where it was, and cut off.
    height = 300.dp
    compose.waitForIdle()
    assertNull(days.lastOrNull())
  }

  /** The keyboard, faked here, takes room from under the screen without scrolling it. */
  @Test
  @Config(qualifiers = SCREENSHOT_DEVICE)
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun `a keyboard that covers the line under the note takes the day off the screen`() {
    lateinit var view: View
    val days = mutableListOf<LocalDate?>()
    compose.setContent {
      view = LocalView.current
      AppShell(ShellLook(ThemeName.CLASSIC, tide = false, tideLevel = 0.0), Tab.LOG, {}, 0) {
        LogScreen(LogStates.typical, {}, { days += it })
      }
    }
    node(SAVED_LINE).performScrollTo()
    compose.waitForIdle()
    assertEquals(LOG_TODAY, days.lastOrNull())

    keyboard(view, view.height * 2 / 5)
    assertNull(days.lastOrNull())

    keyboard(view, 0)
    assertEquals(LOG_TODAY, days.lastOrNull())
  }

  private fun keyboard(view: View, height: Int) {
    compose.runOnUiThread {
      view.dispatchApplyWindowInsets(
          WindowInsets.Builder()
              .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, height))
              .setVisible(WindowInsets.Type.ime(), height > 0)
              .build()
      )
    }
    compose.waitForIdle()
  }

  @Test
  fun `the app pausing saves the note`() {
    // An activity of the test's own, which it can pause.
    val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
    activity.get().setContent {
      TidalTheme(ThemeName.CLASSIC) { LogScreen(LogStates.empty, { events += it }, {}) }
    }
    compose.waitForIdle()

    // Stop comes only after the leave animation, too late if the app is ended then.
    activity.pause()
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
        if (it == Tab.LOG) LogScreen(LogStates.busy, {}, {})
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
        LogScreen(LogStates.typical, {}, {})
      }
    }
    val bar = node("Home").fetchSemanticsNode().boundsInRoot
    field(NOTE_FIELD).performScrollTo().performClick()
    val keyboard = view.height * 2 / 5
    keyboard(view, keyboard)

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

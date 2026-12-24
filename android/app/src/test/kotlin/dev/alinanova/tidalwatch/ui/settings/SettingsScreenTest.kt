package dev.alinanova.tidalwatch.ui.settings

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val DAYS_LABEL = "Heads-up this many days before"
private const val DELETE = "Delete everything"
private const val INTRO =
    "All logs, settings and your key will be removed from this phone. This cannot be undone. " +
        "Maybe save a backup first."

/** What Settings says to a screen reader, what its controls send, and where the slots draw. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp")
class SettingsScreenTest {
  @get:Rule val compose = createComposeRule()

  private val events = mutableListOf<SettingsEvent>()
  private var state by mutableStateOf(SettingsStates.typical)

  private fun show(
      initial: SettingsState = SettingsStates.typical,
      slots: Map<SettingsSlot, @Composable () -> Unit> = emptyMap(),
  ) {
    state = initial
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) { SettingsScreen(state, { events += it }, slots = slots) }
    }
  }

  private fun node(text: String) = compose.onNodeWithText(text)

  private fun tap(text: String) = node(text).performScrollTo().performClick()

  private fun role(role: Role) = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

  private fun texts(matcher: SemanticsMatcher) =
      compose.onAllNodes(matcher).fetchSemanticsNodes().map {
        it.config[SemanticsProperties.Text].joinToString { text -> text.text }
      }

  private fun inDialog(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isDialog()))

  private fun top(text: String) = node(text).fetchSemanticsNode().boundsInRoot.top

  @Test
  fun `deleting everything takes what was typed and not saved with it`() {
    val typed: @Composable () -> Unit = {
      var taps by remember { mutableIntStateOf(0) }
      TextButton({ taps++ }) { Text("Typed $taps") }
    }
    show(slots = mapOf(SettingsSlot.TIPS to typed))
    tap("Typed 0")
    state = state.copy(askingToDelete = true)
    inDialog("Keep it").performClick()
    node("Typed 1").assertExists()

    inDialog(DELETE).performClick()

    node("Typed 0").assertExists()
    assertEquals(SettingsEvent.DeleteConfirmed, events.last())
  }

  @Test
  fun `what is typed after a delete is kept through a rotation`() {
    val typed: @Composable () -> Unit = {
      var taps by rememberSaveable { mutableIntStateOf(0) }
      TextButton({ taps++ }) { Text("Typed $taps") }
    }
    val tester = StateRestorationTester(compose)
    state = SettingsStates.typical.copy(askingToDelete = true)
    tester.setContent {
      TidalTheme(ThemeName.CLASSIC) {
        SettingsScreen(state, { events += it }, slots = mapOf(SettingsSlot.TIPS to typed))
      }
    }
    inDialog(DELETE).performClick()
    state = state.copy(askingToDelete = false)
    tap("Typed 0")

    tester.emulateSavedInstanceStateRestore()

    node("Typed 1").assertExists()
  }

  @Test
  fun `the cards come in the web app's order, with the version under them`() {
    show()

    val words =
        listOf(
            "Colour theme",
            "Tide background",
            "Heads-up",
            "Things I wear or use",
            "Your data",
            "App version 0.1.0",
        )
    val tops = words.map(::top)
    assertEquals(tops.sorted(), tops)
    node("App updates").assertDoesNotExist()
    node("Check for updates").assertDoesNotExist()
    node("They stay calm when shark week is far off and get taller and faster as it gets closer.")
        .assertExists()
    node("Optional. Only used to make tips fit you.").assertExists()
    node("Your logs stay on this phone, apart from backups and what is sent for tips.")
        .assertExists()
  }

  @Test
  fun `the themes are radio buttons named as in the web app, the chosen one selected`() {
    show(SettingsStates.typical.copy(theme = ThemeName.PURPLE))

    // The swatches are decoration: the name is all that is read.
    assertEquals(
        listOf(
            "Classic",
            "Ocean",
            "Purple",
            "Kelp",
            "Trans pride",
            "Non-binary",
            "Agender",
            "Match my wallpaper",
        ),
        texts(role(Role.RadioButton)),
    )
    node("Purple").assertIsSelected()
    node("Classic").assertIsNotSelected()
  }

  @Test
  fun `a theme tapped is sent`() {
    show()

    tap("Trans pride")
    tap("Match my wallpaper")

    assertEquals(
        listOf<SettingsEvent>(
            SettingsEvent.ThemeTapped(ThemeName.TRANS),
            SettingsEvent.ThemeTapped(ThemeName.WALLPAPER),
        ),
        events,
    )
  }

  @Test
  fun `the tide's row is one switch, on or off`() {
    show()

    val row = compose.onNode(role(Role.Switch))
    assertEquals(
        listOf("Gentle waves behind the screen"),
        texts(role(Role.Switch)),
    )
    assertEquals(
        ToggleableState.On,
        row.fetchSemanticsNode().config[SemanticsProperties.ToggleableState],
    )
    row.performClick()
    state = state.copy(tide = false)
    compose.waitForIdle()
    assertEquals(
        ToggleableState.Off,
        row.fetchSemanticsNode().config[SemanticsProperties.ToggleableState],
    )
    node("Gentle waves behind the screen").performClick()

    assertEquals(
        listOf<SettingsEvent>(SettingsEvent.TideSet(false), SettingsEvent.TideSet(true)),
        events,
    )
  }

  @Test
  fun `the days are read with their label, and picked from 1 to 7`() {
    show()

    assertEquals(listOf("$DAYS_LABEL, 3"), texts(role(Role.DropdownList)))
    tap(DAYS_LABEL)
    val choices = texts(hasClickAction() and hasAnyAncestor(isPopup()))
    assertEquals((1..7).map { it.toString() }, choices)
    compose.onNode(hasText("3") and hasAnyAncestor(isPopup())).assertIsSelected()
    compose.onNode(hasText("5") and hasAnyAncestor(isPopup())).performClick()

    assertEquals(listOf<SettingsEvent>(SettingsEvent.HeadsUpDaysPicked(5)), events)
    compose.onNode(isPopup()).assertDoesNotExist()
  }

  @Test
  fun `things say whether they are selected, and their taps are sent`() {
    show()

    node("binder").assertIsSelected()
    node("cup").assertIsNotSelected()
    node("heat pad").assertIsSelected()
    tap("cup")
    tap("heat pad")

    assertEquals(
        listOf<SettingsEvent>(
            SettingsEvent.GearTapped("cup"),
            SettingsEvent.GearTapped("heat pad"),
        ),
        events,
    )
  }

  @Test
  fun `Add and the keyboard's Done add a thing and empty the field`() {
    show()
    val field = compose.onNode(hasSetTextAction())

    field.performTextInput(" sling ")
    node("Add").performClick()
    field.performTextInput("heat pad")
    field.performImeAction()
    field.performTextInput("  ")
    node("Add").performClick()

    assertEquals(
        listOf<SettingsEvent>(
            SettingsEvent.GearAdded(" sling "),
            SettingsEvent.GearAdded("heat pad"),
        ),
        events,
    )
  }

  @Test
  fun `Delete everything only asks`() {
    show()

    node(INTRO).assertDoesNotExist()
    tap(DELETE)

    assertEquals(listOf<SettingsEvent>(SettingsEvent.DeleteTapped), events)
  }

  @Test
  fun `the question has the web app's words and two answers`() {
    show(SettingsStates.typical.copy(askingToDelete = true))

    inDialog("Delete everything?").assertExists()
    inDialog(INTRO).assertExists()
    inDialog("Keep it").performClick()
    inDialog(DELETE).performClick()

    assertEquals(
        listOf<SettingsEvent>(SettingsEvent.DeleteClosed, SettingsEvent.DeleteConfirmed),
        events,
    )
  }

  @Test
  fun `a filled slot draws at its place`() {
    show(slots = SettingsSlot.entries.associateWith { slot -> { Text(slot.name) } })

    val inOrder =
        listOf(
            DAYS_LABEL,
            "HEADS_UP",
            "Things I wear or use",
            "Add",
            "TIPS",
            "APP_LOCK",
            "Your data",
            "Your logs stay on this phone, apart from backups and what is sent for tips.",
            "YOUR_DATA",
            DELETE,
        )
    val tops = inOrder.map(::top)
    assertEquals(tops.sorted(), tops)
  }

  @Test
  fun `a slot that is not filled draws nothing`() {
    show(slots = mapOf(SettingsSlot.TIPS to { Text("TIPS") }))

    node("TIPS").assertExists()
    for (slot in SettingsSlot.entries - SettingsSlot.TIPS) node(slot.name).assertDoesNotExist()
  }

  @Test
  @Config(qualifiers = "en-rUS-w360dp-h2000dp")
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun `every target is 48dp on a narrow phone`() {
    show()

    val targets = compose.onAllNodes(hasClickAction() or hasSetTextAction()).fetchSemanticsNodes()
    // Eight themes, the switch, the days, ten things, the field, Add and Delete.
    assertEquals(23, targets.size)
    val least = with(compose.density) { 48.dp.roundToPx() }
    for (target in targets) {
      // The drawn size, not the touch area that Compose adds around a small target.
      val size = target.boundsInRoot.size
      assertTrue(size.toString(), size.width >= least && size.height >= least)
    }
  }
}

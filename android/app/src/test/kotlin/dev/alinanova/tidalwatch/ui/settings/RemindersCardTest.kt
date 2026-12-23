package dev.alinanova.tidalwatch.ui.settings

import android.Manifest
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import dev.alinanova.tidalwatch.core.model.CheckinMode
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

private const val TOGGLE = "Phone reminders"
private const val ROW = "Notification settings"
private const val SHARK = "During shark week"
private const val MORE = "During shark week + now and then"

/** Stands in for Android's question: keeps what was asked, and answers when told to. */
private class Questions : ActivityResultRegistry(), ActivityResultRegistryOwner {
  val asked = mutableListOf<Pair<Int, Any?>>()

  override val activityResultRegistry = this

  override fun <I, O> onLaunch(
      requestCode: Int,
      contract: ActivityResultContract<I, O>,
      input: I,
      options: ActivityOptionsCompat?,
  ) {
    asked += requestCode to input
  }

  fun answer(granted: Boolean) {
    dispatchResult(asked.last().first, granted)
  }
}

/** The reminder settings: what they show, what they send and when they ask. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp")
class RemindersCardTest {
  @get:Rule val compose = createComposeRule()

  private var state by mutableStateOf(RemindersState(false, CheckinMode.OFF))
  private var asks = false
  private val events = mutableListOf<RemindersEvent>()
  private val questions = Questions()

  private val content: @Composable () -> Unit = {
    CompositionLocalProvider(LocalActivityResultRegistryOwner provides questions) {
      TidalTheme(ThemeName.CLASSIC) {
        RemindersCard(
            state,
            {
              events += it
              asks && it is RemindersEvent.RemindersSet
            },
        )
      }
    }
  }

  private fun node(text: String) = compose.onNodeWithText(text)

  /** The events apart from the two that drawing the card sends. */
  private fun sent() = events.filterNot {
    it == RemindersEvent.Arrived || it == RemindersEvent.ToFront
  }

  private fun hasRole(role: Role) = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

  @Test
  fun `drawn, it says it arrived and came to the front, and asks nothing`() {
    asks = true
    compose.setContent(content)
    compose.waitForIdle()

    assertEquals(setOf(RemindersEvent.Arrived, RemindersEvent.ToFront), events.toSet())
    assertTrue(questions.asked.isEmpty())
    node("The banner on the Home screen always works.", substring = true).assertExists()
    node("A gentle nudge", substring = true).assertExists()
    node("Check-in reminders").assertExists()
  }

  private fun node(text: String, substring: Boolean) =
      compose.onNodeWithText(text, substring = substring)

  @Test
  fun `the switch and the chips show the state and send what is tapped`() {
    compose.setContent(content)

    node(TOGGLE).assertIsOff().assert(hasRole(Role.Switch)).performClick()
    node("Off").assertIsSelected().assert(hasRole(Role.RadioButton))
    node(SHARK).assertIsNotSelected().assert(hasRole(Role.RadioButton)).performClick()
    node(MORE).assert(hasRole(Role.RadioButton))
    node(ROW).assert(hasRole(Role.Button)).performClick()
    state = RemindersState(true, CheckinMode.MORE)

    node(TOGGLE).assertIsOn()
    node(MORE).assertIsSelected()
    node("Off").assertIsNotSelected()
    assertEquals(
        listOf(
            RemindersEvent.RemindersSet(true),
            RemindersEvent.CheckinPicked(CheckinMode.SHARK),
            RemindersEvent.NotificationSettingsTapped,
        ),
        sent(),
    )
  }

  @Test
  fun `a sentence takes the place of its setting's note, and is announced`() {
    compose.setContent(content)
    state =
        RemindersState(
            false,
            CheckinMode.OFF,
            ReminderSentence.REMINDERS_OFF,
            ReminderSentence.CHECK_INS_OFF,
        )

    val polite = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
    node("Phone reminders are off.").assert(polite)
    node("Check-ins are off.").assert(polite)
    node("The banner on the Home screen", substring = true).assertDoesNotExist()
    node("A gentle nudge", substring = true).assertDoesNotExist()
  }

  @Test
  fun `asked to, it asks for the notification permission and hands the answer back`() {
    asks = true
    compose.setContent(content)

    for (granted in listOf(true, false)) {
      node(TOGGLE).performClick()
      compose.runOnIdle { questions.answer(granted) }
    }

    assertEquals(
        List(2) { Manifest.permission.POST_NOTIFICATIONS },
        questions.asked.map { it.second },
    )
    assertEquals(
        listOf(true, false),
        sent().filterIsInstance<RemindersEvent.PermissionAnswered>().map { it.granted },
    )
  }

  @Test
  fun `the answer arrives though the activity was made anew under the question`() {
    asks = true
    val tester = StateRestorationTester(compose)
    tester.setContent(content)
    node(TOGGLE).performClick()

    tester.emulateSavedInstanceStateRestore()
    compose.runOnIdle { questions.answer(true) }

    assertEquals(
        listOf(RemindersEvent.RemindersSet(true), RemindersEvent.PermissionAnswered(true)),
        sent(),
    )
    // Made anew is not an arrival: the sentences stay.
    assertEquals(1, events.count { it == RemindersEvent.Arrived })
  }

  @Test
  fun `opened again, as from another tab, it arrives again`() {
    var there by mutableStateOf(true)
    compose.setContent { if (there) content() }
    compose.waitForIdle()

    there = false
    compose.waitForIdle()
    there = true
    compose.waitForIdle()

    assertEquals(2, events.count { it == RemindersEvent.Arrived })
  }

  @Test
  fun `after Delete everything it arrives again, so that no sentence stays`() {
    val settings = SettingsStates.typical.copy(askingToDelete = true)
    var screen by mutableStateOf(settings)
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) {
        SettingsScreen(
            screen,
            { screen = settings.copy(askingToDelete = false) },
            slots = mapOf(SettingsSlot.HEADS_UP to content),
        )
      }
    }
    compose.waitForIdle()

    compose.onAllNodes(hasText("Delete everything") and hasClickAction()).onLast().performClick()
    compose.waitForIdle()

    assertEquals(2, events.count { it == RemindersEvent.Arrived })
  }

  @Test
  @Config(qualifiers = "en-rUS-w360dp-h2000dp")
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun `every target is 48dp on a narrow phone`() {
    compose.setContent(content)

    val targets = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
    // The switch, the three choices and the row.
    assertEquals(5, targets.size)
    val least = with(compose.density) { 48.dp.roundToPx() }
    for (target in targets) {
      val size = target.boundsInRoot.size
      assertTrue(size.toString(), size.width >= least && size.height >= least)
    }
  }
}

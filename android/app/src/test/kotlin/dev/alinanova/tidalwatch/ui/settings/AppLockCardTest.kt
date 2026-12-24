package dev.alinanova.tidalwatch.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.alinanova.tidalwatch.core.lock.LockCardEvent
import dev.alinanova.tidalwatch.core.lock.LockCardState
import dev.alinanova.tidalwatch.core.lock.LockEvent
import dev.alinanova.tidalwatch.core.lock.LockSentence
import dev.alinanova.tidalwatch.core.lock.LockSheet
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val PIN_SWITCH = "Ask for a PIN when the app opens"
private const val BIOMETRIC_SWITCH = "Use fingerprint or face"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h2000dp")
class AppLockCardTest {
  @get:Rule val compose = createComposeRule()

  private val events = mutableListOf<LockCardEvent>()
  private var state by mutableStateOf(LockCardState())
  private var there by mutableStateOf(true)

  private fun show(first: LockCardState) {
    state = first
    compose.setContent { if (there) AppLockCard(state, { events += it }) }
    compose.waitForIdle()
    // Both are told of, in either order.
    assertEquals(setOf(LockCardEvent.Arrived, LockCardEvent.ToFront), events.toSet())
    events.clear()
  }

  private fun text(words: String) = compose.onNodeWithText(words)

  private fun tapped(vararg words: String): List<LockCardEvent> {
    events.clear()
    for (word in words) text(word).performClick()
    return events.toList()
  }

  @Test
  fun `all off, the switches ask to be on and there is no PIN to change`() {
    show(LockCardState(biometricOffered = true))

    text(PIN_SWITCH).assertIsOff()
    text(BIOMETRIC_SWITCH).assertIsOff().assertIsEnabled()
    text("Change PIN").assertDoesNotExist()
    assertEquals(
        listOf(
            LockCardEvent.PinSet(true),
            LockCardEvent.BiometricSet(true),
            LockCardEvent.HideSet(true),
        ),
        tapped(PIN_SWITCH, BIOMETRIC_SWITCH, "Hide in recent apps"),
    )
    // A switch shows what is stored, not what was tapped.
    text(PIN_SWITCH).assertIsOff()
  }

  @Test
  fun `with nothing to offer the switch cannot be turned on, and says why`() {
    show(LockCardState())

    text(BIOMETRIC_SWITCH).assertIsNotEnabled()
    text("Add a fingerprint or face in your phone's settings to use this.").assertExists()
  }

  @Test
  fun `what is on can be switched off though it cannot be offered`() {
    show(LockCardState(pinOn = true, biometricOn = true))

    text(BIOMETRIC_SWITCH).assertIsOn().assertIsEnabled()
    text("Add a fingerprint or face in your phone's settings to use this.").assertDoesNotExist()
    text("Change PIN").assertHasClickAction()
    assertEquals(
        listOf(
            LockCardEvent.PinSet(false),
            LockCardEvent.ChangePin,
            LockCardEvent.BiometricSet(false),
        ),
        tapped(PIN_SWITCH, "Change PIN", BIOMETRIC_SWITCH),
    )
  }

  @Test
  fun `the sheet passes on its keys and shows the wait`() {
    show(LockCardState(pinOn = true, sheet = LockSheet.CurrentPin(typed = 2)))

    text("Enter your current PIN").assertExists()
    compose.onNodeWithContentDescription("2 digits typed").assertExists()
    assertEquals(
        listOf(
            LockCardEvent.Key(LockEvent.Digit(7)),
            LockCardEvent.Key(LockEvent.Ok),
            LockCardEvent.Closed,
        ),
        tapped("7", "OK", "Cancel"),
    )

    state = state.copy(sheet = LockSheet.CurrentPin(says = LockSentence.TooManyTries(30)))

    text("Too many tries. Please wait 30 seconds, then try again.").assertExists()
    text("7").assertIsNotEnabled()
  }

  @Test
  fun `the new PIN is asked for twice`() {
    show(LockCardState(sheet = LockSheet.NewPin()))
    text("Choose a PIN").assertExists()

    state = state.copy(sheet = LockSheet.NewPin(again = true))
    text("Type it again").assertExists()

    state = state.copy(sheet = LockSheet.NewPin(says = LockSentence.NewPinsDiffer))
    text("Those two did not match. Start again.").assertExists()
  }

  @Test
  fun `a card that is gone closes its sheet`() {
    show(LockCardState(sheet = LockSheet.NewPin()))

    there = false
    compose.waitForIdle()

    assertEquals(listOf<LockCardEvent>(LockCardEvent.Closed), events)
  }
}

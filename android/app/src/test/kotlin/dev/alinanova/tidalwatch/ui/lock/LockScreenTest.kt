package dev.alinanova.tidalwatch.ui.lock

import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.lock.ForgotQuestion
import dev.alinanova.tidalwatch.core.lock.LockEvent
import dev.alinanova.tidalwatch.core.lock.LockSentence
import dev.alinanova.tidalwatch.core.lock.LockState
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

private val POLITE =
    SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
private val SILENT = SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion)

private const val RESTORED =
    "Your logs were restored. Unlock with your phone's screen lock, then set the app lock " +
        "again in Settings."

/** A narrow and short phone. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w360dp-h640dp")
class LockScreenTest {
  @get:Rule val compose = createComposeRule()

  private val events = mutableListOf<LockEvent>()
  private var state by mutableStateOf(lockState())
  private lateinit var density: Density

  private fun show(first: LockState) {
    state = first
    compose.setContent {
      density = LocalDensity.current
      TidalTheme(ThemeName.CLASSIC) { LockScreen(state, { events.add(it) }) }
    }
  }

  private fun change(next: LockState) {
    state = next
    compose.waitForIdle()
  }

  private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

  private fun absent(text: String) = compose.onNodeWithText(text).assertDoesNotExist()

  private fun delete() = compose.onNodeWithContentDescription("Delete")

  @Test
  fun `the keys send their events`() {
    show(lockState())

    for (digit in 0..9) tap(digit.toString())
    delete().performScrollTo().performClick()
    tap("OK")
    tap("Forgot PIN?")

    assertEquals(
        (0..9).map(LockEvent::Digit) +
            listOf(LockEvent.Delete, LockEvent.Ok, LockEvent.ForgotTapped),
        events,
    )
  }

  @Test
  fun `every target is at least 48dp and every key at least 64dp high`() {
    show(lockState(biometric = true))

    with(density) {
      for (target in compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()) {
        val bounds = target.size
        assertTrue(bounds.toString(), minOf(bounds.width, bounds.height) >= 48.dp.roundToPx())
      }
      for (key in listOf("0", "5", "OK")) {
        val height = compose.onNodeWithText(key).fetchSemanticsNode().size.height
        assertTrue(height >= 64.dp.roundToPx())
      }
      assertTrue(delete().fetchSemanticsNode().size.height >= 64.dp.roundToPx())
    }
  }

  @Test
  fun `each way of opening is offered as it is set`() {
    show(lockState())
    compose.onNodeWithText("Enter your PIN").assertExists()
    absent("or use your fingerprint or face")
    absent("Use fingerprint or face")

    change(lockState(biometric = true))
    compose.onNodeWithText("or use your fingerprint or face").assertExists()
    tap("Use fingerprint or face")
    assertEquals(listOf<LockEvent>(LockEvent.BiometricTapped), events)

    change(lockState(pin = false, biometric = true))
    absent("Enter your PIN")
    absent("1")
    compose.onNodeWithText("Can't unlock?").assertExists()
  }

  @Test
  fun `after a restore there is the sentence, Unlock and a way to start over, and no pad`() {
    show(lockState(pin = false, restored = true))

    compose.onNodeWithText(RESTORED).assertExists()
    absent("Enter your PIN")
    absent("1")
    absent("Use fingerprint or face")
    tap("Unlock")
    tap("Can't unlock?")
    assertEquals(listOf(LockEvent.BiometricTapped, LockEvent.ForgotTapped), events)

    change(lockState(pin = false, restored = true, busy = true))
    compose.onNodeWithText("Unlock").assertIsNotEnabled()
  }

  @Test
  fun `the dots say how many digits are typed`() {
    show(lockState(typed = 3))
    compose.onNodeWithContentDescription("3 digits typed").assert(POLITE)

    change(lockState(typed = 1))
    compose.onNodeWithContentDescription("1 digit typed").assertExists()
  }

  @Test
  fun `a check leaves the keys where they are, and off`() {
    show(lockState(typed = 4))
    val before = compose.onNodeWithText("5").fetchSemanticsNode().positionInRoot

    change(lockState(typed = 4, busy = true))

    compose.onNodeWithText("5").assertIsNotEnabled()
    assertEquals(before, compose.onNodeWithText("5").fetchSemanticsNode().positionInRoot)
  }

  @Test
  fun `a wait is read out as it starts and as it ends, not each second`() {
    val wait = "Too many tries. Please wait %d seconds, then try again."
    show(lockState(says = LockSentence.DidNotMatch))
    compose.onNodeWithText("That PIN did not match. Try again.").assert(POLITE)

    change(lockState(says = LockSentence.TooManyTries(30)))
    compose.onNodeWithText(wait.format(30)).assert(POLITE)
    compose.onNodeWithText("5").assertIsNotEnabled()

    change(lockState(says = LockSentence.TooManyTries(29)))
    compose.onNodeWithText(wait.format(29)).assert(SILENT)
    change(lockState(says = LockSentence.TooManyTries(28)))
    compose.onNodeWithText(wait.format(28)).assert(SILENT)

    change(lockState(says = LockSentence.TryAgainNow))
    compose.onNodeWithText("You can try again now.").assert(POLITE)
    compose.onNodeWithText("5").assertIsEnabled()
  }

  @Test
  fun `a lock that cannot be read has no pad and no prompt, only the way to start over`() {
    show(lockState(pin = false, says = LockSentence.Unreadable, readable = false))

    compose.onNodeWithText("The lock could not be read, so the app stays locked.").assertExists()
    absent("1")
    absent("Use fingerprint or face")
    tap("Forgot PIN?")
    assertEquals(listOf<LockEvent>(LockEvent.ForgotTapped), events)

    change(state.copy(forgot = ForgotQuestion.EXPLAIN))
    compose
        .onNodeWithText("A PIN cannot be recovered, not even by the app.", substring = true)
        .assertExists()
  }

  @Test
  fun `with no screen lock and nothing else there is only OK`() {
    show(lockState(pin = false, says = LockSentence.NoScreenLock))

    absent("Can't unlock?")
    absent("Forgot PIN?")
    tap("OK")

    assertEquals(listOf<LockEvent>(LockEvent.NoticeRead), events)
  }

  @Test
  fun `with no screen lock and a PIN the pad stays, with no second OK`() {
    show(lockState(says = LockSentence.NoScreenLock))

    compose.onNodeWithText("Forgot PIN?").assertExists()
    tap("OK")

    assertEquals(listOf<LockEvent>(LockEvent.Ok), events)
  }

  @Test
  fun `the first question explains, and is left out of screenshots`() {
    show(lockState(biometric = true, forgot = ForgotQuestion.EXPLAIN))

    compose
        .onNodeWithText(
            "A PIN cannot be recovered, not even by the app. The only way back in is to delete " +
                "everything on this phone and start over. After that you can load a backup, if " +
                "you saved one. You can also open the app with your fingerprint or face and set " +
                "a new PIN in Settings."
        )
        .assertExists()
    val window = checkNotNull(ShadowDialog.getLatestDialog().window)
    assertTrue(window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
    tap("Keep trying")
    tap("Delete everything and start over")

    assertEquals(listOf(LockEvent.KeepTrying, LockEvent.DeleteTapped), events)
  }

  @Test
  fun `without a PIN the first question has the same way out`() {
    show(lockState(pin = false, biometric = true, forgot = ForgotQuestion.EXPLAIN))

    compose
        .onNodeWithText(
            "The app cannot unlock for you without your fingerprint, your face or your phone's " +
                "screen lock. The only way back in is to delete everything on this phone and " +
                "start over. After that you can load a backup, if you saved one."
        )
        .assertExists()
  }

  @Test
  fun `the last question deletes or cancels`() {
    show(lockState(forgot = ForgotQuestion.SURE))

    compose.onNodeWithText("Are you sure?").assertExists()
    tap("Yes, delete everything")
    tap("Cancel")

    assertEquals(listOf(LockEvent.DeleteConfirmed, LockEvent.DeleteCancelled), events)
  }

  private fun dismiss() {
    compose
        .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss))
        .onFirst()
        .performSemanticsAction(SemanticsActions.Dismiss)
    compose.waitForIdle()
  }

  @Test
  fun `closing the first question is Keep trying`() {
    show(lockState(forgot = ForgotQuestion.EXPLAIN))

    dismiss()

    assertEquals(listOf<LockEvent>(LockEvent.KeepTrying), events)
  }

  @Test
  fun `closing the last question is Cancel`() {
    show(lockState(forgot = ForgotQuestion.SURE))

    dismiss()

    assertEquals(listOf<LockEvent>(LockEvent.DeleteCancelled), events)
  }
}

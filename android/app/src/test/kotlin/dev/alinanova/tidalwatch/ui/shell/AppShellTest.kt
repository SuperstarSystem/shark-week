package dev.alinanova.tidalwatch.ui.shell

import android.graphics.Insets
import android.view.View
import android.view.WindowInsets
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.common.Failure
import dev.alinanova.tidalwatch.ui.common.QuestionSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val LOADED = ShellLook(ThemeName.CLASSIC, tide = true, tideLevel = 0.0)

@RunWith(RobolectricTestRunner::class)
class AppShellTest {
  @get:Rule val compose = createComposeRule()

  private val tab = mutableStateOf(Tab.HOME)
  private lateinit var back: OnBackPressedDispatcher

  private fun show(look: ShellLook?) = compose.setContent {
    back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
    AppShell(look, tab.value, { tab.value = it }, splashes = 0) {}
  }

  private fun goBack() {
    compose.runOnUiThread { back.onBackPressed() }
    compose.waitForIdle()
  }

  @Test
  fun `before the data there are no words`() {
    show(look = null)

    compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).assertCountEquals(0)
  }

  @Test
  fun `the bottom bar selects the tab tapped`() {
    show(LOADED)

    compose.onNodeWithText("History").performClick()

    assertEquals(Tab.HISTORY, tab.value)
    compose.onNodeWithText("History").assertIsSelected()
  }

  @Test
  @Config(qualifiers = "w411dp-h900dp")
  // For the real widths of text.
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun `at every font size a label keeps clear of the screen's edge or goes`() {
    val fontScale = mutableFloatStateOf(1f)
    var density = 1f
    compose.setContent {
      density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale.floatValue)) {
        AppShell(LOADED, Tab.HOME, {}, splashes = 0) {}
      }
    }

    val seen = mutableSetOf<Boolean>()
    for (percent in 100..200 step 2) {
      fontScale.floatValue = percent / 100f
      compose.waitForIdle()
      val label =
          compose.onAllNodesWithText("Settings", useUnmergedTree = true).fetchSemanticsNodes()
      seen += label.isNotEmpty()
      val edge = compose.onRoot().fetchSemanticsNode().boundsInRoot.right
      for (node in label) {
        val gap = (edge - node.boundsInRoot.right) / density
        assertTrue("$percent%: $gap dp", gap >= 4f)
      }
    }
    assertEquals("both with labels and without", setOf(true, false), seen)
  }

  @Test
  fun `a failure is said at the bottom, once, above the bar`() {
    val failure = mutableStateOf<Failure?>(null)
    val said = mutableListOf<Failure>()
    compose.setContent {
      AppShell(
          LOADED,
          Tab.HOME,
          {},
          splashes = 0,
          notice = ShellNotice(failure.value) { said += it },
      ) {}
    }
    val sentence = "That could not be saved. Your phone may be out of space."
    compose.onNodeWithText(sentence).assertDoesNotExist()

    failure.value = Failure.SAVE
    compose.waitForIdle()

    val shown = compose.onNodeWithText(sentence).fetchSemanticsNode().boundsInRoot
    val bar = compose.onNodeWithText("Home").fetchSemanticsNode().boundsInRoot
    assertTrue("$shown $bar", shown.bottom <= bar.top)

    compose.mainClock.advanceTimeBy(60_000)
    assertEquals(listOf(Failure.SAVE), said)
  }

  /** With the keyboard up, faked here: what covers the bar would cover the sentence too. */
  @Test
  @Config(qualifiers = "w411dp-h900dp")
  fun `a failure is said above the keyboard`() {
    lateinit var view: View
    compose.setContent {
      view = LocalView.current
      AppShell(LOADED, Tab.LOG, {}, splashes = 0, notice = ShellNotice(Failure.SAVE) {}) {}
    }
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

    val shown =
        compose
            .onNodeWithText("That could not be saved. Your phone may be out of space.")
            .fetchSemanticsNode()
            .boundsInRoot
    assertTrue("$shown above ${view.height - keyboard}", shown.bottom <= view.height - keyboard)
  }

  @Test
  fun `a failure waits while a sheet is in front, and is said once it has closed`() {
    val failure = mutableStateOf<Failure?>(null)
    val open = mutableStateOf(true)
    val said = mutableListOf<Failure>()
    compose.setContent {
      // Robolectric gives a sheet's window no focus and takes none from the one under it, so the
      // shell's window is told here what Android would tell it: not in front while the sheet is.
      val window = LocalWindowInfo.current
      val under =
          object : WindowInfo by window {
            override val isWindowFocused
              get() = !open.value
          }
      CompositionLocalProvider(LocalWindowInfo provides under) {
        AppShell(
            LOADED,
            Tab.HOME,
            {},
            splashes = 0,
            notice = ShellNotice(failure.value) { said += it },
        ) {
          if (open.value) QuestionSheet({ open.value = false }) { Text("The question") }
        }
      }
    }
    val sentence = "That could not be saved. Your phone may be out of space."
    compose.onNodeWithText("The question").assertExists()

    failure.value = Failure.SAVE
    compose.waitForIdle()

    // Behind the sheet it could not be seen, and it would count as said all the same.
    compose.onNodeWithText(sentence).assertDoesNotExist()
    compose.mainClock.advanceTimeBy(60_000)
    assertEquals(emptyList<Failure>(), said)

    open.value = false
    compose.waitForIdle()

    compose.onNodeWithText("The question").assertDoesNotExist()
    compose.onNodeWithText(sentence).assertExists()
    compose.mainClock.advanceTimeBy(60_000)
    assertEquals(listOf(Failure.SAVE), said)
  }

  @Test
  fun `a failed read is said also before there is anything to show`() {
    compose.setContent {
      AppShell(null, Tab.HOME, {}, 0, notice = ShellNotice(Failure.READ) {}) {}
    }

    compose.onNodeWithText("Your logs could not be read just now.").assertExists()
  }

  @Test
  fun `back from each other tab goes home`() {
    show(LOADED)

    for (other in Tab.entries - Tab.HOME) {
      tab.value = other
      compose.waitForIdle()
      goBack()

      assertEquals(Tab.HOME, tab.value)
    }
  }

  @Test
  fun `on Home back is left to the system`() {
    show(LOADED)
    compose.waitForIdle()

    assertFalse(back.hasEnabledCallbacks())
  }
}

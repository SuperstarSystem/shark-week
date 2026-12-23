package dev.alinanova.tidalwatch.ui.shell

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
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

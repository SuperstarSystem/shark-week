package dev.alinanova.tidalwatch.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.model.ThemeName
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What keeps its place in a right to left language. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class RightToLeftTest {
  @get:Rule val compose = createComposeRule()

  @Composable
  private fun RightToLeft(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content)
  }

  @Test
  fun `the fin swims the same way`() {
    var count by mutableIntStateOf(0)
    val swim =
        @Composable { ->
          Box(Modifier.size(300.dp, 80.dp).testTag("swim")) {
            FinSplash(count, Modifier.align(AbsoluteAlignment.BottomLeft))
          }
        }
    var mirrored by mutableStateOf(false)
    compose.setContent {
      val direction = if (mirrored) LayoutDirection.Rtl else LayoutDirection.Ltr
      CompositionLocalProvider(LocalLayoutDirection provides direction) {
        Box(Modifier.background(Color.White)) { swim() }
      }
    }
    compose.mainClock.autoAdvance = false

    /** One swim, caught half a second in: where the wave under the fin is. */
    fun wave(): List<Int> {
      count++
      compose.waitForIdle()
      compose.mainClock.advanceTimeBy(500)
      val pixels = compose.onNodeWithTag("swim").captureToImage().toPixelMap()
      val at =
          (0 until pixels.width * pixels.height).filter {
            pixels[it % pixels.width, it / pixels.width] == ClassicWave
          }
      compose.mainClock.advanceTimeBy(SWIM_MILLIS.toLong())
      return at
    }

    val leftToRight = wave()
    mirrored = true
    val rightToLeft = wave()

    assertTrue("No fin is drawn", leftToRight.isNotEmpty())
    assertEquals(leftToRight, rightToLeft)
  }

  @Test
  fun `the number pad keeps its keys in place`() {
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) {
        RightToLeft { NumberPad(0, true, "", PadKeys({}, {}, {})) }
      }
    }

    val one = compose.onNodeWithText("1").getBoundsInRoot()
    val three = compose.onNodeWithText("3").getBoundsInRoot()

    assertTrue(one.left < three.left)
  }

  @Test
  fun `the name is on the right in the top bar, also with no flag stripe under it`() {
    compose.setContent {
      RightToLeft { AppShell(ShellLook(ThemeName.CLASSIC, false, 0.0), Tab.HOME, {}, 0) {} }
    }

    val screen = compose.onRoot().getBoundsInRoot()
    val name = compose.onNodeWithText("Tidal Watch").getBoundsInRoot()

    assertTrue(name.left > screen.right - name.right)
  }
}

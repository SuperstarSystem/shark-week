package dev.alinanova.tidalwatch.ui.shell

import android.graphics.Insets
import android.view.View
import android.view.WindowInsets
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_DEVICE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val CUTOUT = 150
private const val STATUS_BAR = 120

/** A phone on its side, with the camera cutout at the left, faked here. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class ShellInsetsTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `the tide reaches both edges, and the content stays clear of the cutout`() {
    lateinit var view: View
    compose.setContent {
      view = LocalView.current
      AppShell(ShellLook(ThemeName.CLASSIC, tide = true, tideLevel = 1.0), Tab.HOME, {}, 0) {
        Text("content")
      }
    }
    compose.runOnUiThread {
      view.dispatchApplyWindowInsets(
          WindowInsets.Builder()
              .setInsets(WindowInsets.Type.displayCutout(), Insets.of(CUTOUT, 0, 0, 0))
              .build()
      )
    }
    compose.waitForIdle()

    val content = compose.onNodeWithText("content").fetchSemanticsNode().boundsInRoot
    assertEquals(CUTOUT.toFloat(), content.left)
    val picture = compose.onRoot().captureToImage().asAndroidBitmap()
    val bar = compose.onNodeWithText("Home").fetchSemanticsNode().boundsInRoot
    // Low in the tide, just over the bottom bar, against the background beside the title.
    val low = bar.top.toInt() - bar.height.toInt()
    val background = picture.getPixel(1, content.top.toInt() + 1)
    assertNotEquals(background, picture.getPixel(1, low))
    assertNotEquals(background, picture.getPixel(picture.width - 2, low))
  }

  @Test
  fun `the content is under the header in every frame after the status bar's height arrives`() {
    lateinit var view: View
    compose.setContent {
      view = LocalView.current
      AppShell(ShellLook(ThemeName.CLASSIC, tide = true, tideLevel = 1.0), Tab.HOME, {}, 0) {
        Text("content")
      }
    }
    compose.waitForIdle()
    compose.mainClock.autoAdvance = false
    compose.runOnUiThread {
      view.dispatchApplyWindowInsets(
          WindowInsets.Builder()
              .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, STATUS_BAR, 0, 0))
              .build()
      )
    }
    // Each frame on its own, as a phone draws them: the header and the content never overlap.
    repeat(4) {
      compose.mainClock.advanceTimeByFrame()
      val header = compose.onNodeWithText("Tidal Watch").fetchSemanticsNode().boundsInRoot
      val content = compose.onNodeWithText("content").fetchSemanticsNode().boundsInRoot
      assertTrue(
          "frame $it: header ${header.bottom}, content ${content.top}",
          content.top >= header.bottom,
      )
    }
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()
    val header = compose.onNodeWithText("Tidal Watch").fetchSemanticsNode().boundsInRoot
    assertTrue(header.top >= STATUS_BAR)
  }
}

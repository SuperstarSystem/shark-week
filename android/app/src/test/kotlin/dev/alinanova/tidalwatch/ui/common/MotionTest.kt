package dev.alinanova.tidalwatch.ui.common

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** The phone's duration scale, which a test sets as the "remove animations" setting would. */
private class Scale : MotionDurationScale {
  var factor by mutableFloatStateOf(1f)
  override val scaleFactor
    get() = factor
}

/** What moves: the tide and the fin. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MotionTest {
  private val scale = Scale()

  @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = scale))

  private val count = mutableIntStateOf(3)
  private val tester = StateRestorationTester(compose)

  /** Set to have animations come back as the fin takes in a new count. */
  private var backAfterNextSplash = false

  private fun showSplash() {
    tester.setContent {
      Box(Modifier.fillMaxSize().background(Color.White)) {
        // Effects start in the order they are composed in, so this one runs ahead of the fin's:
        // after the fin has read the setting for the screen, and before its animation would start.
        LaunchedEffect(count.intValue) { if (backAfterNextSplash) scale.factor = 1f }
        FinSplash(count.intValue, Modifier.align(AbsoluteAlignment.BottomLeft))
      }
    }
    compose.mainClock.autoAdvance = false
  }

  private fun showTide(enabled: Boolean = true) {
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC, dark = false) {
        Box(Modifier.fillMaxSize().background(Color.White)) {
          TideBackground(1.0, enabled, Modifier.align(AbsoluteAlignment.BottomLeft))
        }
      }
    }
    compose.mainClock.autoAdvance = false
  }

  private fun after(millis: Long): Bitmap {
    compose.mainClock.advanceTimeBy(millis)
    return compose.onRoot().captureToImage().asAndroidBitmap()
  }

  private fun Bitmap.pixels() =
      IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

  /** Whether the splash's wave is to be seen. */
  private fun swimming(millis: Long = 500) = ClassicWave.toArgb() in after(millis).pixels()

  private fun nextSplash() {
    count.intValue++
    compose.waitForIdle()
  }

  @Test
  fun `the fin swims once for each new splash, not when it first appears`() {
    showSplash()
    assertFalse(swimming())

    nextSplash()
    assertTrue(swimming())
    assertFalse(swimming(1_000))

    nextSplash()
    assertTrue(swimming())
  }

  @Test
  fun `the fin does not swim again after a rotation`() {
    showSplash()
    nextSplash()
    assertTrue(swimming())
    after(1_000)

    tester.emulateSavedInstanceStateRestore()

    assertFalse(swimming())
  }

  @Test
  fun `a count that starts again from nothing is not a splash`() {
    showSplash()

    count.intValue = 0

    assertFalse(swimming())
  }

  @Test
  fun `with animations removed the fin does not swim, until they are back`() {
    scale.factor = 0f
    showSplash()
    // Back before any frame of the splash: one that came while they were removed is not played.
    // Compose alone would not show this, as it ends an animation at once while they are removed.
    backAfterNextSplash = true
    nextSplash()
    assertFalse(swimming())
    assertEquals(1f, scale.factor)
    backAfterNextSplash = false
    compose.mainClock.advanceTimeByFrame()
    nextSplash()
    assertTrue(swimming())
  }

  @Test
  fun `a removal of animations is seen at once, and so is their return`() {
    var removed = false
    compose.setContent { removed = animationsRemoved() }
    assertFalse(removed)

    for (factor in listOf(0f, 2f, 0f)) {
      scale.factor = factor
      compose.waitForIdle()
      assertEquals(factor == 0f, removed)
    }
  }

  @Test
  fun `a wave with no drift is not shifted, and the middle one drifts the other way`() {
    assertEquals(0f, driftShift(null, reversed = false))
    assertEquals(0f, driftShift(null, reversed = true))
    assertEquals(0.25f, driftShift(0.25f, reversed = false))
    assertEquals(0.75f, driftShift(0.25f, reversed = true))
  }

  @Test
  fun `a tide that is off draws nothing`() {
    showTide(enabled = false)

    assertEquals(listOf(Color.White.toArgb()), after(100).pixels().distinct())
  }

  @Test
  fun `neither the tide nor the fin is there for a screen reader, or takes a touch`() {
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) {
        TideBackground(1.0, enabled = true)
        FinSplash(0)
      }
    }

    assertEquals(0, compose.onRoot().fetchSemanticsNode().children.size)
  }
}

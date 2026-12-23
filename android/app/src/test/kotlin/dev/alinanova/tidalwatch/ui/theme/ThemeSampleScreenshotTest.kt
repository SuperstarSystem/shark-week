package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.alinanova.tidalwatch.core.model.ThemeName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Android's largest font size. */
private const val LARGEST_FONT = 2f

/** [ThemeSample] in every named set, and in two of them with the largest font. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class ThemeSampleScreenshotTest(private val shot: Shot) {
  class Shot(val theme: ThemeName, val dark: Boolean, val largeFont: Boolean = false) {
    override fun toString() =
        theme.key + (if (dark) "-dark" else "-light") + (if (largeFont) "-large-font" else "")
  }

  // Ahead of the Compose rule, whose activity takes the font size it starts with.
  @get:Rule(order = 0)
  val fontSize =
      object : ExternalResource() {
        override fun before() {
          if (shot.largeFont) RuntimeEnvironment.setFontScale(LARGEST_FONT)
        }
      }

  @get:Rule(order = 1) val compose = createComposeRule()

  @Test
  fun picture() {
    lateinit var density: Density
    compose.setContent {
      density = LocalDensity.current
      TidalTheme(shot.theme, shot.dark) { ThemeSample(shot.theme) }
    }

    compose.onRoot().captureRoboImage("$shot.png", SCREENSHOT_OPTIONS)

    // Nothing is left to scroll to: all of the sample is in the picture.
    val scroll =
        compose
            .onNode(hasScrollAction())
            .fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
    assertEquals(0f, scroll.maxValue())

    with(density) {
      if (shot.largeFont) {
        // Android's scaling is not linear: small text doubles, large text grows less.
        assertTrue(12.sp.toDp() == 24.dp)
        assertTrue(30.sp.toDp() < 60.dp)
      }
      val targets = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
      // Two filled and outlined buttons, seven chips, the switch's row and four tabs.
      assertTrue(targets.size == 14)
      for (target in targets) {
        val bounds = target.touchBoundsInRoot
        assertTrue(bounds.toString(), minOf(bounds.width, bounds.height) >= 48.dp.roundToPx())
      }
    }
  }

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    fun shots(): List<Shot> =
        NAMED_THEMES.flatMap { listOf(Shot(it, dark = false), Shot(it, dark = true)) } +
            Shot(ThemeName.CLASSIC, dark = false, largeFont = true) +
            Shot(ThemeName.TRANS, dark = true, largeFont = true)
  }
}

package dev.alinanova.tidalwatch.ui.home

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.tide.tideLevel
import dev.alinanova.tidalwatch.ui.shell.AppShell
import dev.alinanova.tidalwatch.ui.shell.ShellLook
import dev.alinanova.tidalwatch.ui.shell.Tab
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_DEVICE
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_OPTIONS
import dev.alinanova.tidalwatch.ui.theme.fontSizeRule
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

/** Home inside the shell, with made-up data. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class HomeScreenshotTest(private val shot: Shot) {
  class Shot(
      val name: String,
      val history: History,
      val theme: ThemeName = ThemeName.CLASSIC,
      val dark: Boolean = false,
      val largeFont: Boolean = false,
      /** For a screen longer than the phone: a device tall enough to show all of it. */
      val height: Int? = null,
      /** For a narrow phone. */
      val width: Int? = null,
      /** The tide's level, when not the history's own. */
      val level: Double? = null,
  ) {
    override fun toString() = "home-$name"
  }

  @get:Rule(order = 0) val fontSize = fontSizeRule { shot.largeFont }

  @get:Rule(order = 0)
  val screen =
      object : ExternalResource() {
        override fun before() {
          if (shot.dark) RuntimeEnvironment.setQualifiers("+night")
          shot.width?.let { RuntimeEnvironment.setQualifiers("+w${it}dp") }
          shot.height?.let { RuntimeEnvironment.setQualifiers("+h${it}dp") }
        }
      }

  @get:Rule(order = 1) val compose = createComposeRule()

  @Test
  fun picture() {
    lateinit var density: Density
    val level = shot.level ?: tideLevel(shot.history, HOME_TODAY)
    compose.setContent {
      density = LocalDensity.current
      AppShell(ShellLook(shot.theme, tide = true, tideLevel = level), Tab.HOME, {}, 0) {
        HomeScreen(homeStateOf(shot.history), {})
      }
    }

    compose.onRoot().captureRoboImage("$shot.png", SCREENSHOT_OPTIONS)

    // Nothing is left to scroll to: all of the screen is in the picture.
    val scroll =
        compose
            .onNode(hasScrollAction())
            .fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
    assertEquals(0f, scroll.maxValue())
    with(density) {
      for (target in compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()) {
        val bounds = target.touchBoundsInRoot
        assertTrue(bounds.toString(), minOf(bounds.width, bounds.height) >= 48.dp.roundToPx())
      }
    }
  }

  companion object {
    private const val TALL = 1100

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    fun shots(): List<Shot> =
        listOf(
            Shot("no-data", HomeHistories.none),
            Shot("one-start", HomeHistories.oneStart),
            Shot("guess-with-hints", HomeHistories.hints),
            Shot("heads-up", HomeHistories.headsUp, height = TALL),
            Shot("active", HomeHistories.active),
            Shot("start-card", HomeHistories.startCard, height = TALL),
            Shot("active-classic-dark", HomeHistories.active, dark = true),
            // Not while active, so it takes a picture of its own.
            Shot("heads-up-classic-dark", HomeHistories.headsUp, dark = true, height = TALL),
            // The fact over a full tide, which the history of a full screen does not reach by
            // itself.
            Shot("busy-full-tide", HomeHistories.busy, height = 1300, level = 1.0),
            Shot("busy", HomeHistories.busy, height = 1300),
            Shot("classic-dark", HomeHistories.hints, dark = true),
            Shot("trans-dark", HomeHistories.hints, theme = ThemeName.TRANS, dark = true),
            Shot("large-font", HomeHistories.hints, largeFont = true, height = 2000),
            // Symptoms of 40 characters have to wrap inside their chips here.
            Shot(
                "busy-narrow-large-font",
                HomeHistories.busy,
                largeFont = true,
                width = 360,
                height = 2800,
            ),
        )
  }
}

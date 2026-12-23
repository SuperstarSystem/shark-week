package dev.alinanova.tidalwatch.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.common.sheetColor
import dev.alinanova.tidalwatch.ui.shell.AppShell
import dev.alinanova.tidalwatch.ui.shell.ShellLook
import dev.alinanova.tidalwatch.ui.shell.Tab
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_DEVICE
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_OPTIONS
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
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

private const val TAG = "shot"

/** Settings inside the shell, with made-up data. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class SettingsScreenshotTest(private val shot: Shot) {
  class Shot(
      val name: String,
      val state: SettingsState = SettingsStates.typical,
      val dark: Boolean = false,
      val largeFont: Boolean = false,
      /** For a screen longer than the phone: a device tall enough to show all of it. */
      val height: Int? = null,
      /** For a narrow phone. */
      val width: Int? = null,
      /** Scrolled to the end, on a phone of the usual height. */
      val bottom: Boolean = false,
  ) {
    override fun toString() = "settings-$name"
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
    compose.setContent {
      density = LocalDensity.current
      val look = ShellLook(shot.state.theme, tide = shot.state.tide, tideLevel = 0.3)
      AppShell(look, Tab.SETTINGS, {}, 0) { SettingsScreen(shot.state, {}) }
    }
    val scroller =
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
    fun scroll() = scroller.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
    if (shot.bottom) {
      // To the very end: scrolling to the last line alone leaves out the space under it.
      scroller.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, Float.MAX_VALUE) }
      compose.waitForIdle()
      assertEquals(scroll().maxValue(), scroll().value())
    }

    compose.onRoot().captureRoboImage("$shot.png", SCREENSHOT_OPTIONS)

    if (shot.height == null) return
    // Nothing is left to scroll to: all of the screen is in the picture.
    assertEquals(0f, scroll().maxValue())
    with(density) {
      for (target in compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()) {
        val bounds = target.boundsInRoot
        assertTrue(bounds.toString(), minOf(bounds.width, bounds.height) >= 48.dp.roundToPx())
      }
    }
  }

  companion object {
    private const val NARROW = 360

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    fun shots(): List<Shot> =
        listOf(
            Shot("top"),
            Shot("bottom", bottom = true),
            Shot("whole", height = 1600),
            Shot(
                "trans-dark",
                SettingsStates.typical.copy(theme = ThemeName.TRANS, tide = false),
                dark = true,
                height = 1600,
            ),
            Shot("large-font", largeFont = true, height = 2600),
            Shot("narrow-large-font", width = NARROW, largeFont = true, height = 3200),
        )
  }
}

/** Each card alone, and the question before everything is deleted. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class SettingsCardScreenshotTest(private val shot: Shot) {
  class Shot(
      val name: String,
      val dark: Boolean = false,
      val theme: ThemeName = ThemeName.CLASSIC,
      val onSheet: Boolean = false,
      val content: @Composable () -> Unit,
  ) {
    override fun toString() = "settings-$name"
  }

  @get:Rule(order = 0)
  val screen =
      object : ExternalResource() {
        override fun before() {
          if (shot.dark) RuntimeEnvironment.setQualifiers("+night")
        }
      }

  @get:Rule(order = 1) val compose = createComposeRule()

  @Test
  fun picture() {
    compose.setContent {
      TidalTheme(shot.theme) {
        val colors = MaterialTheme.colorScheme
        val under = if (shot.onSheet) sheetColor else colors.background
        Surface(Modifier.testTag(TAG), color = under) {
          Box(Modifier.padding(if (shot.onSheet) 0.dp else 14.dp)) { shot.content() }
        }
      }
    }

    compose.onNodeWithTag(TAG).captureRoboImage("$shot.png", SCREENSHOT_OPTIONS)
  }

  companion object {
    private val typical = SettingsStates.typical

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    fun shots(): List<Shot> =
        listOf(
            Shot("card-theme") { ThemeCard(typical.theme, {}) },
            Shot("card-theme-dark", dark = true, theme = ThemeName.WALLPAPER) {
              ThemeCard(ThemeName.WALLPAPER, {})
            },
            Shot("card-tide") { TideCard(typical.tide, {}) },
            Shot("card-heads-up") { HeadsUpCard(typical.headsUpDays, {}) },
            Shot("card-gear") { GearCard(typical.gear, typical.selectedGear, {}) },
            Shot("card-data") { DataCard({}) },
            Shot("delete-question", onSheet = true) { DeleteSheetContent({}) },
        )
  }
}

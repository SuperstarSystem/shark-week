package dev.alinanova.tidalwatch.ui.history

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.tide.tideLevel
import dev.alinanova.tidalwatch.ui.shell.AppShell
import dev.alinanova.tidalwatch.ui.shell.ShellLook
import dev.alinanova.tidalwatch.ui.shell.Tab
import dev.alinanova.tidalwatch.ui.theme.FixedFlowColors
import dev.alinanova.tidalwatch.ui.theme.LocalFlowColors
import dev.alinanova.tidalwatch.ui.theme.RED_SEED
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_DEVICE
import dev.alinanova.tidalwatch.ui.theme.captureGuarded
import dev.alinanova.tidalwatch.ui.theme.fontSizeRule
import dev.alinanova.tidalwatch.ui.theme.wallpaperScheme
import java.time.YearMonth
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

/** History inside the shell, with made-up data. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class HistoryScreenshotTest(private val shot: Shot) {
  class Shot(
      val name: String,
      val history: History,
      val month: YearMonth = YearMonth.from(HISTORY_TODAY),
      val theme: ThemeName = ThemeName.CLASSIC,
      val dark: Boolean = false,
      val largeFont: Boolean = false,
      /** For a screen longer than the phone: a device tall enough to show all of it. */
      val height: Int? = null,
      /** For a narrow phone. */
      val width: Int? = null,
      /**
       * Colours a phone takes from a wallpaper, in place of the theme, for a picture without the
       * shell.
       */
      val wallpaper: ColorScheme? = null,
  ) {
    override fun toString() = "history-$name"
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
    val level = tideLevel(shot.history, HISTORY_TODAY)
    compose.setContent {
      density = LocalDensity.current
      val wallpaper = shot.wallpaper
      if (wallpaper == null) {
        AppShell(ShellLook(shot.theme, tide = true, tideLevel = level), Tab.HISTORY, {}, 0) {
          HistoryScreen(historyStateOf(shot.history, shot.month), {})
        }
      } else {
        CompositionLocalProvider(LocalFlowColors provides FixedFlowColors) {
          MaterialTheme(colorScheme = wallpaper) {
            Surface(Modifier.fillMaxSize(), color = wallpaper.background) {
              HistoryScreen(historyStateOf(shot.history, shot.month), {})
            }
          }
        }
      }
    }

    compose.captureGuarded("$shot.png")

    // Nothing is left to scroll to: all of the screen is in the picture.
    val scroll =
        compose
            .onNode(hasScrollAction())
            .fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
    assertEquals(0f, scroll.maxValue())
    with(density) {
      for (target in compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()) {
        // The drawn size, not the touch area that Compose adds around a small target.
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
            Shot("no-data", HistoryMonths.none),
            Shot("typical", HistoryMonths.typical, height = 1100),
            Shot("classic-dark", HistoryMonths.typical, dark = true, height = 1100),
            Shot("trans", HistoryMonths.typical, theme = ThemeName.TRANS, height = 1100),
            Shot(
                "trans-dark",
                HistoryMonths.typical,
                theme = ThemeName.TRANS,
                dark = true,
                height = 1100,
            ),
            // December 2023 starts on a Friday, so with Sunday first its 31 days take six rows.
            // A red wallpaper's main colour is close to the flow shades: see sharkWeekColors.
            Shot(
                "wallpaper-red",
                HistoryMonths.typical,
                height = 1100,
                wallpaper = wallpaperScheme(RED_SEED, dark = false),
            ),
            Shot(
                "wallpaper-red-dark",
                HistoryMonths.typical,
                dark = true,
                height = 1100,
                wallpaper = wallpaperScheme(RED_SEED, dark = true),
            ),
            Shot("six-rows", HistoryMonths.many, month = YearMonth.of(2023, 12), height = 1500),
            Shot("list-one", HistoryMonths.one),
            Shot("list-many", HistoryMonths.many, height = 1500),
            Shot("large-font", HistoryMonths.typical, largeFont = true, height = 2200),
            Shot("narrow", HistoryMonths.typical, width = NARROW, height = 1100),
            Shot(
                "narrow-large-font",
                HistoryMonths.typical,
                width = NARROW,
                largeFont = true,
                height = 2400,
            ),
        )
  }
}

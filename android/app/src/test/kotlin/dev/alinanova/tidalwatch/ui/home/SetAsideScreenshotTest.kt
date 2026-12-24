package dev.alinanova.tidalwatch.ui.home

import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.tide.tideLevel
import dev.alinanova.tidalwatch.ui.shell.AppShell
import dev.alinanova.tidalwatch.ui.shell.ShellLook
import dev.alinanova.tidalwatch.ui.shell.Tab
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_DEVICE
import dev.alinanova.tidalwatch.ui.theme.captureGuarded
import dev.alinanova.tidalwatch.ui.theme.fontSizeRule
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Home with the sentence that the logs were set aside, over the empty history that goes with it,
 * and with the one that the logs came back without the lock, over logs.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class SetAsideScreenshotTest(private val shot: Shot) {
  class Shot(
      val name: String,
      val dark: Boolean = false,
      val largeFont: Boolean = false,
      /** The logs came back without the lock, instead of being set aside. */
      val restored: Boolean = false,
  ) {
    override fun toString() =
        if (restored) "home-restored-without-lock-$name" else "home-set-aside-$name"
  }

  @get:Rule(order = 0) val fontSize = fontSizeRule { shot.largeFont }

  @get:Rule(order = 0)
  val screen =
      object : ExternalResource() {
        override fun before() {
          if (shot.dark) RuntimeEnvironment.setQualifiers("+night")
          // Tall enough to show all of it at the large size.
          if (shot.largeFont) RuntimeEnvironment.setQualifiers("+h1800dp")
        }
      }

  @get:Rule(order = 1) val compose = createComposeRule()

  @Test
  fun picture() {
    val history = if (shot.restored) HomeHistories.hints else HomeHistories.none
    compose.setContent {
      val look = ShellLook(ThemeName.CLASSIC, tide = true, tideLevel(history, HOME_TODAY))
      AppShell(look, Tab.HOME, {}, 0) {
        val state = homeStateOf(history)
        HomeScreen(
            state.copy(logsSetAside = !shot.restored, lockNotRestored = shot.restored),
            {},
        )
      }
    }

    compose.captureGuarded("$shot.png")
  }

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    fun shots(): List<Shot> =
        listOf(
            Shot("light"),
            Shot("dark", dark = true),
            Shot("large-font", largeFont = true),
            Shot("light", restored = true),
            Shot("dark", dark = true, restored = true),
            Shot("large-font", largeFont = true, restored = true),
        )
  }
}

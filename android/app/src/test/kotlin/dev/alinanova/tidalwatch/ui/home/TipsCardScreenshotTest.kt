package dev.alinanova.tidalwatch.ui.home

import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.tips.TipsSentence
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

private const val TIPS =
    "Keep a heat pack close and drink something warm.\n\n" +
        "An early night can help. Be gentle with yourself today."

/** Home with the Tips card, with made-up data and tips. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class TipsCardScreenshotTest(private val shot: Shot) {
  class Shot(
      val name: String,
      val card: TipsCardState,
      val dark: Boolean = false,
      val largeFont: Boolean = false,
      val height: Int = 1200,
      val width: Int? = null,
  ) {
    override fun toString() = "home-tips-$name"
  }

  @get:Rule(order = 0) val fontSize = fontSizeRule { shot.largeFont }

  @get:Rule(order = 0)
  val screen =
      object : ExternalResource() {
        override fun before() {
          if (shot.dark) RuntimeEnvironment.setQualifiers("+night")
          shot.width?.let { RuntimeEnvironment.setQualifiers("+w${it}dp") }
          RuntimeEnvironment.setQualifiers("+h${shot.height}dp")
        }
      }

  @get:Rule(order = 1) val compose = createComposeRule()

  @Test
  fun picture() {
    compose.setContent {
      AppShell(ShellLook(ThemeName.CLASSIC, tide = true, tideLevel = 0.3), Tab.HOME, {}, 0) {
        HomeScreen(homeStateOf(HomeHistories.oneStart), {}, tips = { TipsCard(shot.card, {}, {}) })
      }
    }

    compose.captureGuarded("$shot.png")
  }

  companion object {
    private val ask = TipsCardState(true, includeNotes = false, busy = false, "", null)
    private val told = ask.copy(includeNotes = true, tips = TIPS)
    private val failed = told.copy(sentence = TipsSentence.NOT_REACHED)
    private val gone = told.copy(sentence = TipsSentence.NO_SUCH_MODEL)
    private val waiting = ask.copy(sentence = TipsSentence.WAITING_FOR_CONNECTION)

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    fun shots(): List<Shot> =
        listOf(
            Shot("before", ask),
            Shot("busy", ask.copy(busy = true)),
            Shot("busy-classic-dark", ask.copy(busy = true), dark = true),
            Shot("told", told),
            Shot("failed", failed),
            Shot("waiting", waiting),
            Shot("failed-classic-dark", failed, dark = true),
            Shot("failed-large-font", failed, largeFont = true, height = 2400),
            Shot("failed-narrow-large-font", failed, largeFont = true, width = 360, height = 2800),
            Shot("no-such-model", gone),
            Shot("no-such-model-classic-dark", gone, dark = true),
            Shot("no-such-model-large-font", gone, largeFont = true, height = 2400),
            Shot(
                "no-such-model-narrow-large-font",
                gone,
                largeFont = true,
                width = 360,
                height = 2800,
            ),
        )
  }
}

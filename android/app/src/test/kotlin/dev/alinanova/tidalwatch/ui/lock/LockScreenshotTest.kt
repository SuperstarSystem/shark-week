package dev.alinanova.tidalwatch.ui.lock

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.alinanova.tidalwatch.core.lock.ForgotQuestion
import dev.alinanova.tidalwatch.core.lock.LockSentence
import dev.alinanova.tidalwatch.core.lock.LockState
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.ui.common.sheetColor
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_DEVICE
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
import dev.alinanova.tidalwatch.ui.theme.captureGuarded
import dev.alinanova.tidalwatch.ui.theme.fontSizeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The lock screen and its two questions, in the colours it has while locked. A sheet is a window of
 * its own, so its content is drawn on a surface of the sheet's colour.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class LockScreenshotTest(private val shot: Shot) {
  class Shot(
      val name: String,
      val state: LockState,
      val dark: Boolean = false,
      val largeFont: Boolean = false,
      /** For a screen longer than the phone: a device tall enough to show all of it. */
      val height: Int? = null,
      /** For a narrow phone. */
      val width: Int? = null,
  ) {
    override fun toString() = "lock-$name"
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
    val question = shot.state.forgot != null
    compose.setContent {
      TidalTheme(Settings().theme, dark = shot.dark) {
        if (question) {
          Surface(color = sheetColor) { ForgotSheetContent(shot.state, {}) }
        } else {
          Surface(Modifier.fillMaxSize()) { LockScreen(shot.state, {}) }
        }
      }
    }

    compose.captureGuarded("$shot.png")

    // Nothing is left to scroll to: all of the screen is in the picture.
    if (!question) {
      val scroll =
          compose
              .onNode(hasScrollAction())
              .fetchSemanticsNode()
              .config[SemanticsProperties.VerticalScrollAxisRange]
      assertEquals(0f, scroll.maxValue())
    }
  }

  companion object {
    private const val NARROW = 360
    private val BOTH = lockState(biometric = true)
    private val RESTORED = lockState(pin = false, restored = true)
    private val EXPLAIN = lockState(forgot = ForgotQuestion.EXPLAIN)
    private val SURE = lockState(forgot = ForgotQuestion.SURE)

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    fun shots(): List<Shot> =
        listOf(
            Shot("pin", lockState(typed = 3)),
            Shot("biometric", lockState(pin = false, biometric = true)),
            Shot("both", BOTH),
            Shot("waiting", lockState(says = LockSentence.TooManyTries(30))),
            Shot("wrong-pin", lockState(says = LockSentence.DidNotMatch)),
            Shot(
                "unreadable",
                lockState(pin = false, says = LockSentence.Unreadable, readable = false),
            ),
            Shot("no-screen-lock", lockState(pin = false, says = LockSentence.NoScreenLock)),
            Shot("no-screen-lock-pin", lockState(says = LockSentence.NoScreenLock)),
            Shot("pin-dark", lockState(typed = 3), dark = true),
            Shot("both-dark", BOTH, dark = true),
            Shot("both-large-font", BOTH, largeFont = true, height = 1200),
            Shot(
                "both-narrow-large-font",
                lockState(biometric = true, says = LockSentence.TooManyTries(900)),
                largeFont = true,
                width = NARROW,
                height = 1400,
            ),
            Shot("restored", RESTORED),
            Shot("restored-dark", RESTORED.copy(says = LockSentence.PromptFailed), dark = true),
            Shot(
                "restored-narrow-large-font",
                RESTORED.copy(says = LockSentence.PromptFailed),
                largeFont = true,
                width = NARROW,
                height = 1200,
            ),
            Shot("forgot", EXPLAIN),
            Shot("forgot-biometric-dark", EXPLAIN.copy(biometric = true), dark = true),
            Shot("cannot-unlock", EXPLAIN.copy(pin = false, biometric = true)),
            Shot("sure", SURE),
            Shot("sure-dark", SURE, dark = true),
            Shot(
                "forgot-narrow-large-font",
                EXPLAIN.copy(biometric = true),
                largeFont = true,
                width = NARROW,
                height = 1000,
            ),
            Shot("sure-narrow-large-font", SURE, largeFont = true, width = NARROW),
        )
  }
}

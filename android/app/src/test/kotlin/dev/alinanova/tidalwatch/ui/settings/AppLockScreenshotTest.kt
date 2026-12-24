package dev.alinanova.tidalwatch.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.lock.LockCardState
import dev.alinanova.tidalwatch.core.lock.LockSentence
import dev.alinanova.tidalwatch.core.lock.LockSheet
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.common.sheetColor
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_DEVICE
import dev.alinanova.tidalwatch.ui.theme.TidalTheme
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

private const val TAG = "shot"

/** The "App lock" card whole, and what its sheet shows. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class AppLockScreenshotTest(private val shot: Shot) {
  class Shot(
      val name: String,
      val card: LockCardState? = null,
      val sheet: LockSheet? = null,
      val dark: Boolean = false,
      val largeFont: Boolean = false,
      /** A narrow phone, and tall enough for all of the picture. */
      val narrow: Boolean = false,
  ) {
    override fun toString() = name
  }

  @get:Rule(order = 0) val fontSize = fontSizeRule { shot.largeFont }

  @get:Rule(order = 0)
  val screen =
      object : ExternalResource() {
        override fun before() {
          if (shot.dark) RuntimeEnvironment.setQualifiers("+night")
          if (shot.narrow) RuntimeEnvironment.setQualifiers("+w360dp-h1600dp")
          else if (shot.largeFont) RuntimeEnvironment.setQualifiers("+h1600dp")
        }
      }

  @get:Rule(order = 1) val compose = createComposeRule()

  @Test
  fun picture() {
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC, dark = shot.dark) {
        val card = shot.card
        if (card != null) {
          Surface(Modifier.testTag(TAG), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.padding(14.dp)) { AppLockCard(card, {}) }
          }
        } else {
          Surface(Modifier.testTag(TAG), color = sheetColor) {
            AppLockSheetContent(shot.sheet!!, {})
          }
        }
      }
    }

    compose.captureGuarded("$shot.png", compose.onNodeWithTag(TAG))
  }

  companion object {
    private val OFF = LockCardState(biometricOffered = true)
    private val PIN_ON = OFF.copy(pinOn = true)
    private val BOTH = PIN_ON.copy(biometricOn = true, hideOn = true)

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    fun shots(): List<Shot> =
        listOf(
            Shot("settings-card-lock-off", OFF),
            Shot("settings-card-lock-off-dark", OFF, dark = true),
            Shot("settings-card-lock-pin", PIN_ON),
            Shot("settings-card-lock-both", BOTH),
            Shot("settings-card-lock-both-dark", BOTH, dark = true),
            Shot("settings-card-lock-no-biometric", LockCardState()),
            Shot("settings-card-lock-failed", OFF.copy(says = LockSentence.TryAgainNow)),
            Shot("settings-card-lock-large-font", BOTH, largeFont = true),
            Shot(
                "settings-card-lock-narrow-large-font",
                LockCardState(),
                largeFont = true,
                narrow = true,
            ),
            Shot("sheet-lock-new", sheet = LockSheet.NewPin(typed = 4)),
            Shot("sheet-lock-again", sheet = LockSheet.NewPin(again = true, typed = 2)),
            Shot("sheet-lock-differ", sheet = LockSheet.NewPin(says = LockSentence.NewPinsDiffer)),
            Shot(
                "sheet-lock-differ-narrow-large-font",
                sheet = LockSheet.NewPin(says = LockSentence.NewPinsDiffer),
                largeFont = true,
                narrow = true,
            ),
            Shot("sheet-lock-current", sheet = LockSheet.CurrentPin(typed = 3)),
            Shot(
                "sheet-lock-current-dark",
                sheet = LockSheet.CurrentPin(biometric = true),
                dark = true,
            ),
            Shot(
                "sheet-lock-current-waiting-large-font",
                sheet =
                    LockSheet.CurrentPin(says = LockSentence.TooManyTries(30), biometric = true),
                largeFont = true,
            ),
        )
  }
}

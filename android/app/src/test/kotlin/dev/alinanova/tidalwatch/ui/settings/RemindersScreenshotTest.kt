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
import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.ThemeName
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

private val ALL_OFF = RemindersState(false, CheckinMode.OFF)
private val ON = RemindersState(true, CheckinMode.OFF, ReminderSentence.REMINDERS_ON)

/** The "Heads-up" card whole, with its reminders. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class RemindersScreenshotTest(private val shot: Shot) {
  class Shot(
      val name: String,
      val state: RemindersState,
      val dark: Boolean = false,
      val largeFont: Boolean = false,
      val width: Int? = null,
  ) {
    override fun toString() = "settings-card-heads-up-$name"
  }

  @get:Rule(order = 0) val fontSize = fontSizeRule { shot.largeFont }

  @get:Rule(order = 0)
  val screen =
      object : ExternalResource() {
        override fun before() {
          if (shot.dark) RuntimeEnvironment.setQualifiers("+night")
          shot.width?.let { RuntimeEnvironment.setQualifiers("+w${it}dp") }
          // Tall enough for the whole card with the largest font.
          if (shot.largeFont) RuntimeEnvironment.setQualifiers("+h2000dp")
        }
      }

  @get:Rule(order = 1) val compose = createComposeRule()

  @Test
  fun picture() {
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) {
        Surface(Modifier.testTag(TAG), color = MaterialTheme.colorScheme.background) {
          Box(Modifier.padding(14.dp)) {
            HeadsUpCard(3, {}, extra = { RemindersCard(shot.state, { false }) })
          }
        }
      }
    }

    compose.captureGuarded("$shot.png", compose.onNodeWithTag(TAG))
  }

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    fun shots(): List<Shot> =
        listOf(
            Shot("off", ALL_OFF),
            Shot("on", ON),
            Shot(
                "refused",
                RemindersState(false, CheckinMode.OFF, ReminderSentence.REMINDERS_NOT_ALLOWED),
            ),
            Shot("check-in-shark-week", RemindersState(false, CheckinMode.SHARK)),
            Shot("check-in-more", RemindersState(false, CheckinMode.MORE)),
            Shot("on-classic-dark", ON, dark = true),
            Shot("large-font", ON.copy(checkin = CheckinMode.MORE), largeFont = true),
            Shot("narrow", ON.copy(checkin = CheckinMode.MORE), width = 360),
            Shot(
                "narrow-large-font",
                ON.copy(checkin = CheckinMode.MORE),
                largeFont = true,
                width = 360,
            ),
        )
  }
}

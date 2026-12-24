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
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.tips.ModelChoices
import dev.alinanova.tidalwatch.core.tips.ModelsSentence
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

/** The "Tips from Claude" card alone. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class TipsSettingsScreenshotTest(private val shot: Shot) {
  class Shot(
      val name: String,
      val hasKey: Boolean,
      val dark: Boolean = false,
      val largeFont: Boolean = false,
      val width: Int? = null,
      val models: ModelChoices = TipsModelLists.of(),
  ) {
    override fun toString() = "settings-card-tips-$name"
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
    val state = TipsSettingsState(shot.hasKey, onOpen = shot.hasKey, shot.models)
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) {
        Surface(Modifier.testTag(TAG), color = MaterialTheme.colorScheme.background) {
          Box(Modifier.padding(14.dp)) { TipsSettingsCard(state, {}, {}) }
        }
      }
    }

    compose.captureGuarded("$shot.png", compose.onNodeWithTag(TAG))
  }

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    fun shots(): List<Shot> =
        listOf(Shot("no-key", hasKey = false, models = TipsModelLists.of(emptyList()))) +
            variants("key", TipsModelLists.of()) +
            variants("unlisted", TipsModelLists.unlisted) +
            variants(
                "no-list",
                TipsModelLists.of(emptyList(), sentence = ModelsSentence.NOT_LOADED),
            ) +
            variants("wrong-key", TipsModelLists.of(sentence = ModelsSentence.WRONG_KEY))

    private fun variants(name: String, models: ModelChoices) =
        listOf(
            Shot(name, hasKey = true, models = models),
            Shot("$name-classic-dark", hasKey = true, dark = true, models = models),
            Shot("$name-large-font", hasKey = true, largeFont = true, models = models),
            Shot(
                "$name-narrow-large-font",
                hasKey = true,
                largeFont = true,
                width = 360,
                models = models,
            ),
        )
  }
}

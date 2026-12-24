package dev.alinanova.tidalwatch.words

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_DEVICE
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
 * Pictures in Android's made-up languages: both at the usual size, and the four tabs in the longer
 * one on a narrow phone with the largest font.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class PseudoScreenshotTest(private val shot: Any) {
  private class Shot(
      val prefix: String,
      val language: String,
      val screen: PseudoScreen,
      val long: Boolean = false,
  ) {
    override fun toString() = "$prefix-$screen"
  }

  private val taken = shot as Shot

  @get:Rule(order = 0) val fontSize = fontSizeRule { taken.long }

  @get:Rule(order = 0)
  val phone =
      object : ExternalResource() {
        override fun before() {
          RuntimeEnvironment.setQualifiers(taken.language)
          val size =
              if (taken.long) "+w360dp-h${taken.screen.longHeight}dp"
              else "+h${taken.screen.height}dp"
          RuntimeEnvironment.setQualifiers(size)
          if (taken.screen.small) RuntimeEnvironment.setQualifiers("+mdpi")
        }
      }

  @get:Rule(order = 1) val compose = createComposeRule()

  @Test
  fun picture() {
    compose.setContent { taken.screen.content() }

    compose.captureGuarded("$taken.png")

    // Nothing is left to scroll to: all of the screen is in the picture.
    val scrolls =
        compose
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .fetchSemanticsNodes()
    for (scroll in scrolls) {
      assertEquals(0f, scroll.config[SemanticsProperties.VerticalScrollAxisRange].maxValue())
    }
  }

  companion object {
    private const val TABS = 4

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    fun shots(): List<Any> =
        PICTURED.map { Shot("accented", ACCENTED, it) } +
            PICTURED.map { Shot("rtl", RIGHT_TO_LEFT, it) } +
            PICTURED.take(TABS).map { Shot("longer", ACCENTED, it, long = true) }
  }
}

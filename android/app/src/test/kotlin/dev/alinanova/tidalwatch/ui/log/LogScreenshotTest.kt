package dev.alinanova.tidalwatch.ui.log

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.shell.AppShell
import dev.alinanova.tidalwatch.ui.shell.ShellLook
import dev.alinanova.tidalwatch.ui.shell.Tab
import dev.alinanova.tidalwatch.ui.theme.SCREENSHOT_DEVICE
import dev.alinanova.tidalwatch.ui.theme.captureGuarded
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

/** Log inside the shell, with made-up data. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class LogScreenshotTest(private val shot: Shot) {
  class Shot(
      val name: String,
      val state: LogState,
      val largeFont: Boolean = false,
      /** For a screen longer than the phone: a device tall enough to show all of it. */
      val height: Int? = null,
      /** For a narrow phone. */
      val width: Int? = null,
      val dark: Boolean = false,
  ) {
    override fun toString() = "log-$name"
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
      AppShell(ShellLook(ThemeName.CLASSIC, tide = true, tideLevel = 0.3), Tab.LOG, {}, 0) {
        LogScreen(shot.state, {}, {})
      }
    }

    compose.captureGuarded("$shot.png")

    // Nothing is left to scroll to: all of the screen is in the picture.
    val scroll =
        compose
            .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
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
    /** Log is a little longer than the phone. */
    private const val TALL = 1050

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    fun shots(): List<Shot> =
        listOf(
            Shot("empty", LogStates.empty, height = TALL),
            Shot("typical", LogStates.typical, height = TALL),
            Shot("busy", LogStates.busy, height = 1600),
            Shot("large-font", LogStates.typical, largeFont = true, height = 1700),
            Shot("note-unkept", LogStates.unkept, height = TALL),
            Shot("note-unkept-dark", LogStates.unkept, height = TALL, dark = true),
            Shot("note-unkept-large-font", LogStates.unkept, largeFont = true, height = 1700),
            // Symptoms of 40 characters have to wrap inside their chips here.
            Shot(
                "busy-narrow-large-font",
                LogStates.busy,
                largeFont = true,
                width = 360,
                height = 3000,
            ),
        )
  }
}

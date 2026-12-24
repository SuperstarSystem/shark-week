package dev.alinanova.tidalwatch.ui.shell

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.common.Failure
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

/** The empty shell, and its bars on a narrow phone with the largest font. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = SCREENSHOT_DEVICE)
class ShellScreenshotTest(private val shot: Shot) {
  class Shot(
      val theme: ThemeName,
      val dark: Boolean,
      val narrowLargeFont: Boolean = false,
      val level: Double? = null,
      /** With a failure to say. */
      val failure: Failure? = null,
      /** With the sentence of logs that cannot be read where a screen of them would be. */
      val logsUnread: Boolean = false,
  ) {
    override fun toString() =
        "shell-" +
            theme.key +
            (if (dark) "-dark" else "-light") +
            (if (narrowLargeFont) "-narrow-large-font" else "") +
            (level?.let { "-tide-${(it * 100).toInt()}" } ?: "") +
            (failure?.let { "-${it.name.lowercase().replace('_', '-')}-failed" } ?: "") +
            (if (logsUnread) "-logs-unread" else "")
  }

  @get:Rule(order = 0) val fontSize = fontSizeRule { shot.narrowLargeFont }

  @get:Rule(order = 0)
  val screen =
      object : ExternalResource() {
        override fun before() {
          if (shot.dark) RuntimeEnvironment.setQualifiers("+night")
          if (shot.narrowLargeFont) RuntimeEnvironment.setQualifiers("+w360dp-h640dp")
        }
      }

  @get:Rule(order = 1) val compose = createComposeRule()

  @Test
  fun picture() {
    lateinit var density: Density
    compose.setContent {
      density = LocalDensity.current
      AppShell(
          ShellLook(shot.theme, tide = true, tideLevel = shot.level ?: 0.0),
          Tab.HOME,
          {},
          splashes = 0,
          notice = ShellNotice(shot.failure) {},
      ) {
        LogsUnread(shot.logsUnread)
      }
    }

    compose.captureGuarded("$shot.png")

    val tabs = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
    // A snackbar has nothing to tap.
    assertEquals(Tab.entries.size, tabs.size)
    with(density) {
      for (tab in tabs) {
        val bounds = tab.touchBoundsInRoot
        assertTrue(bounds.toString(), minOf(bounds.width, bounds.height) >= 48.dp.roundToPx())
      }
    }
    // The fin and the stripe say nothing to a screen reader. The tabs are named by their labels,
    // or by their icons when the labels do not fit.
    val described =
        compose
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription))
            .fetchSemanticsNodes()
            .flatMap { it.config[SemanticsProperties.ContentDescription] }
    val expected =
        if (shot.narrowLargeFont) listOf("Home", "Log", "History", "Settings") else emptyList()
    assertEquals(expected, described)
  }

  companion object {
    /** The tide low, rising and full. */
    private val LEVELS = listOf(0.1, 0.6, 1.0)

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    fun shots(): List<Shot> =
        listOf(
            Shot(ThemeName.CLASSIC, dark = false),
            Shot(ThemeName.CLASSIC, dark = true),
            Shot(ThemeName.TRANS, dark = true),
            Shot(ThemeName.CLASSIC, dark = false, narrowLargeFont = true),
            Shot(ThemeName.CLASSIC, dark = false, failure = Failure.SAVE),
            Shot(ThemeName.CLASSIC, dark = true, failure = Failure.READ),
            Shot(ThemeName.CLASSIC, dark = false, narrowLargeFont = true, failure = Failure.SAVE),
            Shot(ThemeName.CLASSIC, dark = false, logsUnread = true),
            Shot(ThemeName.CLASSIC, dark = true, narrowLargeFont = true, logsUnread = true),
            Shot(ThemeName.CLASSIC, dark = false, failure = Failure.SETTINGS_READ),
        ) + LEVELS.map { Shot(ThemeName.CLASSIC, dark = false, level = it) }
  }
}

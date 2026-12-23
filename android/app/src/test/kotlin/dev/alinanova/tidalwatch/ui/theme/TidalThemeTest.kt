package dev.alinanova.tidalwatch.ui.theme

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.ThemeName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class TidalThemeTest {
  @get:Rule val compose = createComposeRule()

  private val modes = listOf(false, true)

  @Test
  fun every_theme_has_the_same_flow_shades_in_light_and_dark() {
    val seen = mutableMapOf<Pair<ThemeName, Boolean>, List<Pair<String, String>?>>()
    compose.setContent {
      for (theme in ThemeName.entries) {
        for (dark in modes) {
          TidalTheme(theme, dark) {
            val flow = LocalFlowColors.current
            seen[theme to dark] =
                FlowLevel.entries.map { level ->
                  flow[level]?.let { it.container.hex() to it.content.hex() }
                }
          }
        }
      }
    }
    compose.waitForIdle()

    // NONE, SPOTTING, LIGHT, MEDIUM, HEAVY
    val shades =
        listOf(
            null,
            "#f4b0a8" to "#3a1210",
            "#ef7f74" to "#2a0d0b",
            "#d23f35" to "#ffffff",
            "#8e1a1a" to "#ffffff",
        )
    val expected = ThemeName.entries.flatMap { theme -> modes.map { theme to it } }
    assertEquals(expected.associateWith { shades }, seen)
  }

  @Test
  fun a_named_theme_gets_its_own_set() {
    val seen = mutableMapOf<Pair<ThemeName, Boolean>, Map<String, String>>()
    compose.setContent {
      for (theme in NAMED_THEMES) {
        for (dark in modes) {
          TidalTheme(theme, dark) { seen[theme to dark] = MaterialTheme.colorScheme.roles() }
        }
      }
    }
    compose.waitForIdle()

    val expected = NAMED_THEMES.flatMap { theme -> modes.map { theme to it } }
    assertEquals(
        expected.associateWith { colorSchemeFor(it.first, it.second).roles() },
        seen,
    )
  }

  @Test
  @Config(qualifiers = "night")
  fun a_phone_in_dark_mode_gets_the_dark_set() {
    assertEquals(colorSchemeFor(ThemeName.CLASSIC, dark = true).roles(), followingThePhone())
  }

  @Test
  @Config(qualifiers = "notnight")
  fun a_phone_in_light_mode_gets_the_light_set() {
    assertEquals(colorSchemeFor(ThemeName.CLASSIC, dark = false).roles(), followingThePhone())
  }

  /** The set that Classic gets when it is not told light or dark. */
  private fun followingThePhone(): Map<String, String> {
    lateinit var seen: Map<String, String>
    compose.setContent {
      TidalTheme(ThemeName.CLASSIC) { seen = MaterialTheme.colorScheme.roles() }
    }
    compose.waitForIdle()
    return seen
  }

  @Test
  fun wallpaper_takes_the_phones_colours() {
    val seen = mutableMapOf<Boolean, ColorScheme>()
    lateinit var context: Context
    compose.setContent {
      context = LocalContext.current
      for (dark in modes) {
        TidalTheme(ThemeName.WALLPAPER, dark) { seen[dark] = MaterialTheme.colorScheme }
      }
    }
    compose.waitForIdle()

    assertEquals(dynamicLightColorScheme(context).roles(), seen.getValue(false).roles())
    assertEquals(dynamicDarkColorScheme(context).roles(), seen.getValue(true).roles())
    for (theme in NAMED_THEMES) {
      for (dark in modes) {
        assertNotEquals(colorSchemeFor(theme, dark).roles(), seen.getValue(dark).roles())
      }
    }
  }
}

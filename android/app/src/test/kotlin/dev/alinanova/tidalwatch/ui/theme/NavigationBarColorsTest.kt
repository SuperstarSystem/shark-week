package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItemColors
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NavigationBarColorsTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun only_the_selected_icon_and_label_differ_from_materials_colours() {
    val seen = mutableListOf<Pair<NavigationBarItemColors, NavigationBarItemColors>>()
    compose.setContent {
      for (theme in NAMED_THEMES) {
        for (dark in listOf(false, true)) {
          TidalTheme(theme, dark) {
            val primary = MaterialTheme.colorScheme.primary
            val material = NavigationBarItemDefaults.colors()
            val expected = material.copy(selectedIconColor = primary, selectedTextColor = primary)
            seen += expected to tidalNavigationBarItemColors()
            // ContrastTest checks primary against this role: it is what the bar is filled with.
            assertEquals(
                MaterialTheme.colorScheme.surfaceContainer,
                NavigationBarDefaults.containerColor,
            )
          }
        }
      }
    }
    compose.waitForIdle()

    assertEquals(NAMED_THEMES.size * 2, seen.size)
    for ((expected, actual) in seen) assertEquals(expected, actual)
  }
}

package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SharkWeekColorsTest {
  private fun contrast(a: Color, b: Color): Double {
    val hi = maxOf(a.luminance(), b.luminance()) + 0.05
    val lo = minOf(a.luminance(), b.luminance()) + 0.05
    return (hi / lo).toDouble()
  }

  @Test
  fun a_red_wallpapers_primary_is_close_to_a_flow_shade() {
    for (dark in listOf(false, true)) {
      val scheme = wallpaperScheme(RED_SEED, dark)
      val near = FixedFlowColors.distanceFromShades(scheme.primary)
      assertTrue("dark=$dark, $near", near < FLOW_DISTANCE)
    }
  }

  @Test
  fun with_a_red_wallpaper_the_fill_is_far_from_every_flow_shade() {
    for (dark in listOf(false, true)) {
      val scheme = wallpaperScheme(RED_SEED, dark)
      val colors = sharkWeekColors(scheme)
      val far = FixedFlowColors.distanceFromShades(colors.fill)
      assertTrue("dark=$dark, $far", far >= FLOW_DISTANCE)
      assertNotEquals(scheme.primary, colors.fill)
      assertTrue(contrast(colors.fill, colors.onFill) >= 4.5)
    }
  }

  @Test
  fun with_a_blue_wallpaper_the_fill_stays_the_primary_colour() {
    for (dark in listOf(false, true)) {
      val scheme = wallpaperScheme(BLUE_SEED, dark)
      assertEquals(SharkWeekColors(scheme.primary, scheme.onPrimary), sharkWeekColors(scheme))
    }
  }

  @Test
  fun every_named_theme_keeps_its_primary_colour() {
    for (theme in NAMED_THEMES) {
      for (dark in listOf(false, true)) {
        val scheme = colorSchemeFor(theme, dark)
        assertEquals(
            "$theme dark=$dark",
            SharkWeekColors(scheme.primary, scheme.onPrimary),
            sharkWeekColors(scheme),
        )
      }
    }
  }
}

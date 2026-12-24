package dev.alinanova.tidalwatch.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SharkWeekColorsTest {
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
      // Dark red has no role 30 away that also shows on the card: the best is 26, against 4.
      assertTrue("dark=$dark, $far", far >= if (dark) 25.0 else FLOW_DISTANCE)
      assertNotEquals(scheme.primary, colors.fill)
      assertTrue(contrast(colors.fill, colors.onFill) >= 4.5)
    }
  }

  @Test
  fun with_a_red_wallpaper_the_fill_reads_on_the_day_and_the_card_behind_it() {
    for (dark in listOf(false, true)) {
      val scheme = wallpaperScheme(RED_SEED, dark)
      val fill = sharkWeekColors(scheme).fill
      for (behind in listOf(scheme.surface, scheme.surfaceContainerLow)) {
        val ratio = contrast(fill, behind)
        assertTrue("dark=$dark, $ratio", ratio >= EDGE_CONTRAST)
      }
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

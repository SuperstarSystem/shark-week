package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import dev.alinanova.tidalwatch.core.model.ThemeName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * The sets that come from the web app, role by role. The values are typed here from index.html, not
 * read from the app's constants.
 */
class ColorValuesTest {
  private data class Web(
      val bg: String,
      val card: String,
      val ink: String,
      val muted: String,
      val line: String,
      val accent: String,
      val accentInk: String,
      val soft: String,
      val warn: String,
      val warnInk: String,
      val secondary: String,
      val onSecondary: String,
  )

  private data class Opposite(val surface: String, val onSurface: String, val primary: String)

  @Test
  fun classic_light() =
      check(
          ThemeName.CLASSIC,
          dark = false,
          Web(
              bg = "#eef2f5",
              card = "#ffffff",
              ink = "#14293a",
              muted = "#586b7b",
              line = "#d3dde4",
              accent = "#1c747b",
              accentInk = "#ffffff",
              soft = "#dcecee",
              warn = "#fff3d6",
              warnInk = "#5a4300",
              secondary = "#586b7b",
              onSecondary = "#ffffff",
          ),
          // The Classic dark set's --bg, --ink and --accent.
          Opposite(surface = "#0c1a29", onSurface = "#e6eef3", primary = "#3fb0b4"),
      )

  @Test
  fun classic_dark() =
      check(
          ThemeName.CLASSIC,
          dark = true,
          Web(
              bg = "#0c1a29",
              card = "#142a3f",
              ink = "#e6eef3",
              muted = "#94a8b6",
              line = "#25415a",
              accent = "#3fb0b4",
              accentInk = "#06222a",
              soft = "#1b3b50",
              warn = "#3a3217",
              warnInk = "#f2deaa",
              secondary = "#6f93ab",
              onSecondary = "#0c1a29",
          ),
          // The Classic light set's --bg, --ink and --accent (accent a little darker than the web
          // app's).
          Opposite(surface = "#eef2f5", onSurface = "#14293a", primary = "#1c747b"),
      )

  @Test
  fun ocean_dark() =
      check(
          ThemeName.OCEAN,
          dark = true,
          Web(
              bg = "#08182e",
              card = "#0f2a4a",
              ink = "#e8f1fb",
              muted = "#9bb4cf",
              line = "#1e4270",
              accent = "#4cc3ff",
              accentInk = "#04203a",
              soft = "#14365c",
              warn = "#1a3a5e",
              warnInk = "#cfe6ff",
              secondary = "#9bb4cf",
              onSecondary = "#08182e",
          ),
          oppositeOfGenerated(ThemeName.OCEAN),
      )

  @Test
  fun purple_dark() =
      check(
          ThemeName.PURPLE,
          dark = true,
          Web(
              bg = "#170f2b",
              card = "#241a42",
              ink = "#efe9fb",
              muted = "#b3a6d3",
              line = "#3b2d66",
              accent = "#c4a8ff",
              accentInk = "#1d0f3d",
              soft = "#31245a",
              warn = "#3a2a63",
              warnInk = "#e8dcff",
              secondary = "#b3a6d3",
              onSecondary = "#170f2b",
          ),
          oppositeOfGenerated(ThemeName.PURPLE),
      )

  @Test
  fun kelp_dark() =
      check(
          ThemeName.KELP,
          dark = true,
          Web(
              bg = "#07201c",
              card = "#0e332c",
              ink = "#e5f5ef",
              muted = "#93bcb0",
              line = "#1d5246",
              accent = "#6fe0b8",
              accentInk = "#03241b",
              soft = "#15463b",
              warn = "#1f4a3c",
              warnInk = "#d6f5e6",
              secondary = "#93bcb0",
              onSecondary = "#07201c",
          ),
          oppositeOfGenerated(ThemeName.KELP),
      )

  @Test
  fun trans_dark() =
      check(
          ThemeName.TRANS,
          dark = true,
          Web(
              bg = "#0d1b2e",
              card = "#15273f",
              ink = "#eef6fb",
              muted = "#a3b8c9",
              line = "#2b4766",
              accent = "#5bcefa",
              accentInk = "#04202e",
              soft = "#1c3556",
              warn = "#3b2431",
              warnInk = "#f5a9b8",
              secondary = "#a3b8c9",
              onSecondary = "#0d1b2e",
          ),
          oppositeOfGenerated(ThemeName.TRANS),
      )

  @Test
  fun nonbinary_dark() =
      check(
          ThemeName.NONBINARY,
          dark = true,
          Web(
              bg = "#121212",
              card = "#1f1f1f",
              ink = "#f4f4f4",
              muted = "#b5b5b5",
              line = "#3a3a3a",
              accent = "#fcf434",
              accentInk = "#2c2c2c",
              soft = "#2b2b2b",
              warn = "#2d2142",
              warnInk = "#dcc2f5",
              secondary = "#b5b5b5",
              onSecondary = "#121212",
          ),
          oppositeOfGenerated(ThemeName.NONBINARY),
      )

  @Test
  fun agender_dark() =
      check(
          ThemeName.AGENDER,
          dark = true,
          Web(
              bg = "#0f0f0f",
              card = "#1c1c1c",
              ink = "#f2f2f2",
              muted = "#b0b0b0",
              line = "#383838",
              accent = "#b8f483",
              accentInk = "#12220a",
              soft = "#262626",
              warn = "#26301f",
              warnInk = "#d4f5b0",
              secondary = "#b0b0b0",
              onSecondary = "#0f0f0f",
          ),
          oppositeOfGenerated(ThemeName.AGENDER),
      )

  @Test
  fun wallpaper_has_no_named_set() {
    for (dark in listOf(false, true)) {
      assertThrows(IllegalArgumentException::class.java) {
        colorSchemeFor(ThemeName.WALLPAPER, dark)
      }
    }
  }

  private fun oppositeOfGenerated(theme: ThemeName): Opposite {
    val light = colorSchemeFor(theme, dark = false).roles()
    return Opposite(
        light.getValue("surface"),
        light.getValue("onSurface"),
        light.getValue("primary"),
    )
  }

  private fun check(theme: ThemeName, dark: Boolean, web: Web, opposite: Opposite) {
    val baseline = (if (dark) darkColorScheme() else lightColorScheme()).roles()
    val expected =
        with(web) {
          mapOf(
              "background" to bg,
              "surface" to bg,
              "surfaceContainerLowest" to bg,
              "surfaceDim" to bg,
              "surfaceContainerLow" to card,
              "surfaceContainer" to card,
              "surfaceContainerHigh" to card,
              "surfaceBright" to card,
              "surfaceContainerHighest" to soft,
              "surfaceVariant" to soft,
              "primaryContainer" to soft,
              "secondaryContainer" to soft,
              "onBackground" to ink,
              "onSurface" to ink,
              "onPrimaryContainer" to ink,
              "onSecondaryContainer" to ink,
              "onSurfaceVariant" to muted,
              "outline" to muted,
              "outlineVariant" to line,
              "primary" to accent,
              "surfaceTint" to accent,
              "onPrimary" to accentInk,
              "secondary" to secondary,
              "onSecondary" to onSecondary,
              "tertiaryContainer" to warn,
              "onTertiary" to warn,
              "onTertiaryContainer" to warnInk,
              "tertiary" to warnInk,
              "primaryFixed" to soft,
              "primaryFixedDim" to soft,
              "secondaryFixed" to soft,
              "secondaryFixedDim" to soft,
              "onPrimaryFixed" to ink,
              "onPrimaryFixedVariant" to ink,
              "onSecondaryFixed" to ink,
              "onSecondaryFixedVariant" to ink,
              "tertiaryFixed" to warn,
              "tertiaryFixedDim" to warn,
              "onTertiaryFixed" to warnInk,
              "onTertiaryFixedVariant" to warnInk,
              "inverseSurface" to opposite.surface,
              "inverseOnSurface" to opposite.onSurface,
              "inversePrimary" to opposite.primary,
              "error" to baseline.getValue("error"),
              "onError" to baseline.getValue("onError"),
              "errorContainer" to baseline.getValue("errorContainer"),
              "onErrorContainer" to baseline.getValue("onErrorContainer"),
              "scrim" to baseline.getValue("scrim"),
          )
        }
    assertEquals(expected.toSortedMap(), colorSchemeFor(theme, dark).roles().toSortedMap())
  }
}

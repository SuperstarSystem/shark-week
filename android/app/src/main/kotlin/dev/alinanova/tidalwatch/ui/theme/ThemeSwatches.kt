package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import dev.alinanova.tidalwatch.core.model.ThemeName

/**
 * The colours that show a theme in Settings, left to right: the preview colours of `THEMES` in
 * index.html. The wallpaper choice shows the colours it would give now.
 */
@Composable
internal fun themeSwatches(theme: ThemeName, dark: Boolean = isSystemInDarkTheme()): List<Color> =
    when (theme) {
      ThemeName.CLASSIC -> ClassicSwatches
      ThemeName.OCEAN -> OceanSwatches
      ThemeName.PURPLE -> PurpleSwatches
      ThemeName.KELP -> KelpSwatches
      ThemeName.TRANS -> TransSwatches
      ThemeName.NONBINARY -> NonbinarySwatches
      ThemeName.AGENDER -> AgenderSwatches
      ThemeName.WALLPAPER ->
          with(wallpaperColorScheme(dark)) { listOf(background, surface, primary, tertiary) }
    }

private val ClassicSwatches =
    listOf(Color(0xff0c1a29), Color(0xff142a3f), Color(0xff3fb0b4), Color(0xff6f93ab))

private val OceanSwatches =
    listOf(Color(0xff08182e), Color(0xff0f2a4a), Color(0xff4cc3ff), Color(0xff9bb4cf))

private val PurpleSwatches =
    listOf(Color(0xff170f2b), Color(0xff241a42), Color(0xffc4a8ff), Color(0xffb3a6d3))

private val KelpSwatches =
    listOf(Color(0xff07201c), Color(0xff0e332c), Color(0xff6fe0b8), Color(0xff93bcb0))

private val TransSwatches =
    listOf(
        Color(0xff5bcefa),
        Color(0xfff5a9b8),
        Color(0xffffffff),
        Color(0xfff5a9b8),
        Color(0xff5bcefa),
    )

private val NonbinarySwatches =
    listOf(Color(0xfffcf434), Color(0xffffffff), Color(0xff9c59d1), Color(0xff2c2c2c))

private val AgenderSwatches =
    listOf(
        Color(0xff000000),
        Color(0xffb9b9b9),
        Color(0xffffffff),
        Color(0xffb8f483),
        Color(0xffffffff),
        Color(0xffb9b9b9),
        Color(0xff000000),
    )

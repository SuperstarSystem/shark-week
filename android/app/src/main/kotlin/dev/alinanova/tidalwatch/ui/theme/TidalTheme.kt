package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import dev.alinanova.tidalwatch.core.model.ThemeName

/** The app's look: the theme's colours, Material's own type and shapes, and the flow shades. */
@Composable
fun TidalTheme(
    theme: ThemeName,
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
  val colors =
      if (theme == ThemeName.WALLPAPER) wallpaperColorScheme(dark) else colorSchemeFor(theme, dark)
  CompositionLocalProvider(LocalFlowColors provides FixedFlowColors) {
    MaterialTheme(colorScheme = colors, content = content)
  }
}

/** The colours the phone takes from its wallpaper. */
@Composable
internal fun wallpaperColorScheme(dark: Boolean): ColorScheme {
  val context = LocalContext.current
  return if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
}

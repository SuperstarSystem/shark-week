package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeTonalSpot

/** A red wallpaper's main colour, and a blue one's. */
internal const val RED_SEED = 0xffd32f2fL
internal const val BLUE_SEED = 0xff1565c0L

/**
 * The colours a phone takes from a wallpaper of one main colour: Material's tonal spot, as
 * Android's own dynamic colours are. Only the roles the calendar's shark-week day looks at are set,
 * and the rest are Material's baseline.
 */
internal fun wallpaperScheme(seed: Long, dark: Boolean): ColorScheme {
  val tonal =
      SchemeTonalSpot(
          sourceColorHct = Hct.fromInt(seed.toInt()),
          isDark = dark,
          contrastLevel = 0.0,
          specVersion = ColorSpec.SpecVersion.SPEC_2021,
          platform = DynamicScheme.Platform.PHONE,
      )
  fun color(argb: Int) = Color(argb)
  val base = if (dark) darkColorScheme() else lightColorScheme()
  return base.copy(
      primary = color(tonal.primary),
      onPrimary = color(tonal.onPrimary),
      secondary = color(tonal.secondary),
      onSecondary = color(tonal.onSecondary),
      secondaryContainer = color(tonal.secondaryContainer),
      onSecondaryContainer = color(tonal.onSecondaryContainer),
      tertiaryContainer = color(tonal.tertiaryContainer),
      onTertiaryContainer = color(tonal.onTertiaryContainer),
      tertiary = color(tonal.tertiary),
      onTertiary = color(tonal.onTertiary),
      background = color(tonal.background),
      onBackground = color(tonal.onBackground),
      surface = color(tonal.surface),
      onSurface = color(tonal.onSurface),
      surfaceVariant = color(tonal.surfaceVariant),
      onSurfaceVariant = color(tonal.onSurfaceVariant),
      inverseSurface = color(tonal.inverseSurface),
      inverseOnSurface = color(tonal.inverseOnSurface),
      surfaceContainerLow = color(tonal.surfaceContainerLow),
      outline = color(tonal.outline),
      outlineVariant = color(tonal.outlineVariant),
  )
}

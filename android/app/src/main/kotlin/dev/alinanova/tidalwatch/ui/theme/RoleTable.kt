package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

/** One set of the web app's variables, named as in index.html without the dashes. */
internal data class WebColors(
    val bg: Color,
    val card: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val accent: Color,
    val accentInk: Color,
    val soft: Color,
    val warn: Color,
    val warnInk: Color,
    val secondary: Color = muted,
    val onSecondary: Color = bg,
)

/** What a set takes from the same theme's other set, for the inverse roles. */
internal data class Opposite(val surface: Color, val onSurface: Color, val primary: Color)

internal val WebColors.asOpposite: Opposite
  get() = Opposite(surface = bg, onSurface = ink, primary = accent)

internal val ColorScheme.asOpposite: Opposite
  get() = Opposite(surface = surface, onSurface = onSurface, primary = primary)

/** The role table. The error roles and the scrim are Material's own, from `baseline`. */
internal fun webColorScheme(web: WebColors, opposite: Opposite, baseline: ColorScheme) =
    with(web) {
      ColorScheme(
          primary = accent,
          onPrimary = accentInk,
          primaryContainer = soft,
          onPrimaryContainer = ink,
          inversePrimary = opposite.primary,
          secondary = secondary,
          onSecondary = onSecondary,
          secondaryContainer = soft,
          onSecondaryContainer = ink,
          tertiary = warnInk,
          onTertiary = warn,
          tertiaryContainer = warn,
          onTertiaryContainer = warnInk,
          background = bg,
          onBackground = ink,
          surface = bg,
          onSurface = ink,
          surfaceVariant = soft,
          onSurfaceVariant = muted,
          surfaceTint = accent,
          inverseSurface = opposite.surface,
          inverseOnSurface = opposite.onSurface,
          error = baseline.error,
          onError = baseline.onError,
          errorContainer = baseline.errorContainer,
          onErrorContainer = baseline.onErrorContainer,
          outline = muted,
          outlineVariant = line,
          scrim = baseline.scrim,
          surfaceBright = card,
          surfaceDim = bg,
          surfaceContainer = card,
          surfaceContainerHigh = card,
          surfaceContainerHighest = soft,
          surfaceContainerLow = card,
          surfaceContainerLowest = bg,
          primaryFixed = soft,
          primaryFixedDim = soft,
          onPrimaryFixed = ink,
          onPrimaryFixedVariant = ink,
          secondaryFixed = soft,
          secondaryFixedDim = soft,
          onSecondaryFixed = ink,
          onSecondaryFixedVariant = ink,
          tertiaryFixed = warn,
          tertiaryFixedDim = warn,
          onTertiaryFixed = warnInk,
          onTertiaryFixedVariant = warnInk,
      )
    }

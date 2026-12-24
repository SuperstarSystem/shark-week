package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.luminance
import kotlin.math.sqrt

/** What a shark-week day on the calendar is drawn with: its fill, its border and its number. */
internal data class SharkWeekColors(val fill: Color, val onFill: Color)

/**
 * The smallest distance (CIE76 delta E, plain distance in CIELAB) from every flow shade at which
 * the shark-week fill cannot be read as one of them. The primary colour of every named theme, light
 * and dark, and of a blue wallpaper is 52 or more from the nearest shade; a red wallpaper's is 25
 * (light) and 4 (dark). 30 sits between, and a difference that size is plain side by side, which is
 * how the calendar shows them.
 */
internal const val FLOW_DISTANCE = 30.0

/** The least contrast (WCAG, as for a line or an icon) the fill needs against what is behind it. */
internal const val EDGE_CONTRAST = 3.0

/**
 * The shark-week fill is the theme's primary colour, unless that is close to a flow shade (a red
 * wallpaper makes it so) or hard to see on the card. Then it is the first of tertiary, secondary,
 * their containers and the inverse surface that is [FLOW_DISTANCE] or more from every shade and has
 * [EDGE_CONTRAST] against the day and the card behind it. If none has both, the one with that
 * contrast that is farthest from the shades, and with none of that, the farthest. The border on a
 * shark-week day has the fill's colour. It can reach 3 to 1 on the card but not on every shade at
 * once (the shades run from pale to deep, and no colour is 3 to 1 from both ends), so against the
 * shades it has the colour distance. Each fill comes with its own "on" colour, which the scheme
 * already makes readable on it (ContrastTest).
 */
internal fun sharkWeekColors(
    scheme: ColorScheme,
    flow: FlowColors = FixedFlowColors,
): SharkWeekColors {
  val choices =
      listOf(
          SharkWeekColors(scheme.primary, scheme.onPrimary),
          SharkWeekColors(scheme.tertiary, scheme.onTertiary),
          SharkWeekColors(scheme.secondary, scheme.onSecondary),
          SharkWeekColors(scheme.tertiaryContainer, scheme.onTertiaryContainer),
          SharkWeekColors(scheme.secondaryContainer, scheme.onSecondaryContainer),
          SharkWeekColors(scheme.inverseSurface, scheme.inverseOnSurface),
      )
  fun SharkWeekColors.seen() =
      minOf(contrast(fill, scheme.surface), contrast(fill, scheme.surfaceContainerLow)) >=
          EDGE_CONTRAST
  fun SharkWeekColors.apart() = flow.distanceFromShades(fill)
  return choices.firstOrNull { it.seen() && it.apart() >= FLOW_DISTANCE }
      ?: choices.filter { it.seen() }.maxByOrNull { it.apart() }
      ?: choices.maxBy { it.apart() }
}

/** The flare WCAG adds to both luminances before dividing them. */
private const val FLARE = 0.05

/** The WCAG contrast ratio of two colours. */
internal fun contrast(a: Color, b: Color): Double {
  val hi = maxOf(a.luminance(), b.luminance()) + FLARE
  val lo = minOf(a.luminance(), b.luminance()) + FLARE
  return hi / lo
}

/** How far [color] is from the nearest flow shade, in CIE76 delta E. */
internal fun FlowColors.distanceFromShades(color: Color): Double = shades.minOf {
  distance(color, it.container)
}

private fun distance(a: Color, b: Color): Double {
  val x = a.convert(ColorSpaces.CieLab)
  val y = b.convert(ColorSpaces.CieLab)
  val l = (x.red - y.red).toDouble()
  val m = (x.green - y.green).toDouble()
  val n = (x.blue - y.blue).toDouble()
  return sqrt(l * l + m * m + n * n)
}

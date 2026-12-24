package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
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

/**
 * The shark-week fill is the theme's primary colour, unless that is close to a flow shade (a red
 * wallpaper makes it so): then the first of tertiary, secondary, their containers and the inverse
 * surface that is far enough from every shade, or else the one that comes nearest to that. The
 * border on a shaded day has the fill's colour, so it also stands out from the shade. Each fill
 * comes with its own "on" colour, which the scheme already makes readable on it (ContrastTest).
 */
internal fun sharkWeekColors(scheme: ColorScheme, flow: FlowColors = FixedFlowColors) =
    listOf(
            SharkWeekColors(scheme.primary, scheme.onPrimary),
            SharkWeekColors(scheme.tertiary, scheme.onTertiary),
            SharkWeekColors(scheme.secondary, scheme.onSecondary),
            SharkWeekColors(scheme.tertiaryContainer, scheme.onTertiaryContainer),
            SharkWeekColors(scheme.secondaryContainer, scheme.onSecondaryContainer),
            SharkWeekColors(scheme.inverseSurface, scheme.inverseOnSurface),
        )
        .let { choices ->
          val far = choices.firstOrNull { flow.distanceFromShades(it.fill) >= FLOW_DISTANCE }
          far ?: choices.maxBy { flow.distanceFromShades(it.fill) }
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

package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import dev.alinanova.tidalwatch.core.model.FlowLevel

/** A calendar day or chip of one flow level: its background and what is written on it. */
data class FlowShade(val container: Color, val content: Color)

/** The web app's flow shades. A shade always means the same, so no theme changes them. */
class FlowColors(
    private val spotting: FlowShade,
    private val light: FlowShade,
    private val medium: FlowShade,
    private val heavy: FlowShade,
) {
  /** Every shade there is, for telling a colour from all of them. */
  val shades: List<FlowShade>
    get() = listOf(spotting, light, medium, heavy)

  /** Null for [FlowLevel.NONE]: no flow has no shade, so draw it like anything unshaded. */
  operator fun get(level: FlowLevel): FlowShade? =
      when (level) {
        FlowLevel.NONE -> null
        FlowLevel.SPOTTING -> spotting
        FlowLevel.LIGHT -> light
        FlowLevel.MEDIUM -> medium
        FlowLevel.HEAVY -> heavy
      }
}

internal val FixedFlowColors =
    FlowColors(
        spotting = FlowShade(Color(0xfff4b0a8), Color(0xff3a1210)),
        light = FlowShade(Color(0xffef7f74), Color(0xff2a0d0b)),
        medium = FlowShade(Color(0xffd23f35), Color(0xffffffff)),
        heavy = FlowShade(Color(0xff8e1a1a), Color(0xffffffff)),
    )

/**
 * Provided by [TidalTheme]. It has no default, so that a screen outside the theme fails at once.
 */
// The theme plan names this: screens read the shades as they read MaterialTheme's colours.
@Suppress("CompositionLocalAllowlist")
val LocalFlowColors = staticCompositionLocalOf<FlowColors> { error("No TidalTheme around this") }

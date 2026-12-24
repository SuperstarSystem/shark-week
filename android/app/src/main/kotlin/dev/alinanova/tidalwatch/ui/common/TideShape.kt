package dev.alinanova.tidalwatch.ui.common

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/** A wave path is drawn over this many steps, in a box this wide and high, as in index.html. */
internal const val TIDE_STEPS = 320
internal const val TIDE_BOX_HEIGHT = 100f

private const val MIDDLE = 55.0

/** Below this level the crests are round; above it they get peakier. */
private const val ROUND_UP_TO = 0.2
private const val SHARPEN_OVER = 0.8

private const val AMPLITUDE = 14.0
private const val AMPLITUDE_RISE = 16.0
private const val HEIGHT = 0.06f
private const val HEIGHT_RISE = 0.16f
private const val OPACITY = 0.08f
private const val OPACITY_RISE = 0.22f
private const val SECONDS = 20f
private const val SECONDS_FALL = 14f

/** One of the web app's three waves: what it adds to the level. */
private class Wave(
    val cycles: Int,
    val phase: Double,
    val amplitude: Double,
    val opacity: Float,
    val slowness: Float,
    val reversed: Boolean,
)

private val WAVES =
    listOf(
        Wave(
            cycles = 2,
            phase = 0.0,
            amplitude = 1.0,
            opacity = 1f,
            slowness = 1f,
            reversed = false,
        ),
        Wave(
            cycles = 3,
            phase = 2.0,
            amplitude = 0.7,
            opacity = 0.7f,
            slowness = 1.35f,
            reversed = true,
        ),
        Wave(
            cycles = 4,
            phase = 4.0,
            amplitude = 0.5,
            opacity = 0.5f,
            slowness = 0.8f,
            reversed = false,
        ),
    )

/**
 * A wave as it is drawn: the heights of its crest in a box 100 high (0 is the top), its opacity,
 * the seconds it takes to drift one screen width, and which way it drifts.
 */
internal data class TideLayer(
    val crest: List<Float>,
    val opacity: Float,
    val seconds: Float,
    val reversed: Boolean,
)

/** The tide at one level. [height] is a part of the screen's height. */
internal data class TideShape(val height: Float, val layers: List<TideLayer>)

/**
 * The web app's `tidePath`: the crest over two screen widths, with [cycles] waves in each, so that
 * it loops. [sharp] goes from 0, round, to 1, peaked.
 */
internal fun tideCrest(cycles: Int, phase: Double, amplitude: Double, sharp: Double): List<Float> =
    List(TIDE_STEPS + 1) { i ->
      val angle = i.toDouble() / TIDE_STEPS * 2 * cycles * 2 * PI + phase
      val wave = (1 - sharp) * sin(angle) + sharp * (1 - 2 * abs(sin(angle / 2)))
      (MIDDLE - amplitude * wave).toFloat()
    }

/** The web app's `applyTide`, for a [level] from 0 to 1. */
internal fun tideShape(level: Double): TideShape {
  val t = level.toFloat()
  val sharp = max(0.0, (level - ROUND_UP_TO) / SHARPEN_OVER)
  val amplitude = AMPLITUDE + AMPLITUDE_RISE * level
  return TideShape(
      height = HEIGHT + HEIGHT_RISE * t,
      layers =
          WAVES.map {
            TideLayer(
                crest = tideCrest(it.cycles, it.phase, amplitude * it.amplitude, sharp),
                opacity = (OPACITY + OPACITY_RISE * t) * it.opacity,
                seconds = (SECONDS - SECONDS_FALL * t) * it.slowness,
                reversed = it.reversed,
            )
          },
  )
}

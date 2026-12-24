package dev.alinanova.tidalwatch.ui.common

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.util.lerp

internal const val SWIM_MILLIS = 1100

/** CSS's ease-in-out, which the web app's keyframes are run with. */
private val EaseInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

private const val IN_AT = 0.15f
private const val OUT_AT = 0.85f
private const val FIRST_STOP = 0.14f
private const val LOW_AT_START = 22f
private const val LOW_AT_END = 4f
private const val PAST_THE_EDGE = 70f

/**
 * Where the splash is: [screens] screen widths and [right] dp from where it starts, [down] dp below
 * its line, and how solid.
 */
internal data class SwimFrame(
    val screens: Float,
    val right: Float,
    val down: Float,
    val alpha: Float,
)

/** The web app's `finswim` keyframes at [progress], from 0 to 1. */
internal fun finSwim(progress: Float): SwimFrame {
  val alpha =
      when {
        progress < IN_AT -> EaseInOut.transform(progress / IN_AT)
        progress <= OUT_AT -> 1f
        else -> 1 - EaseInOut.transform((progress - OUT_AT) / (1 - OUT_AT))
      }
  // The place has no keyframe where the fading out starts: it runs from 15% to the end.
  return if (progress < IN_AT) {
    val t = EaseInOut.transform(progress / IN_AT)
    SwimFrame(lerp(0f, FIRST_STOP, t), 0f, lerp(LOW_AT_START, 0f, t), alpha)
  } else {
    val t = EaseInOut.transform((progress - IN_AT) / (1 - IN_AT))
    SwimFrame(lerp(FIRST_STOP, 1f, t), lerp(0f, PAST_THE_EDGE, t), lerp(0f, LOW_AT_END, t), alpha)
  }
}

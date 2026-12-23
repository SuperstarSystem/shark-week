package dev.alinanova.tidalwatch.ui.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import kotlin.math.roundToInt

private const val MILLIS = 1000

/**
 * The waves behind a screen, higher and livelier the closer [level] is to 1. They drift, unless the
 * phone's animations are removed. Decoration: it takes no touches and says nothing. Nothing is
 * drawn when not [enabled].
 */
@Composable
fun TideBackground(level: Double, enabled: Boolean, modifier: Modifier = Modifier) {
  if (!enabled) return
  val shape = remember(level) { tideShape(level) }
  // The window's frame clock stops while the app is in the background, and the drift with it.
  val drift = if (animationsRemoved()) null else drift(shape)
  val color = MaterialTheme.colorScheme.primary
  val height =
      with(LocalDensity.current) {
        (LocalWindowInfo.current.containerSize.height * shape.height).toDp()
      }
  Spacer(
      modifier.fillMaxWidth().height(height).drawWithCache {
        val paths = shape.layers.map { wavePath(it.crest, size) }
        // The drift is read here only, so that a frame of it draws again and composes nothing.
        onDrawBehind {
          // Clipped here: a clipping modifier would give the tide a place in the semantics tree.
          clipRect {
            shape.layers.forEachIndexed { i, layer ->
              val left = driftShift(drift?.get(i)?.value, layer.reversed)
              translate(left = -left * size.width) {
                drawPath(paths[i], color, alpha = layer.opacity)
              }
            }
          }
        }
      }
  )
}

/**
 * How far to the left a wave is, in screen widths, when it is [done] of the way through its loop.
 * Null means it does not drift, and then none is moved.
 */
internal fun driftShift(done: Float?, reversed: Boolean): Float =
    when {
      done == null -> 0f
      reversed -> 1 - done
      else -> done
    }

/** How far each wave has come through its loop, from 0 to 1. */
@Composable
private fun drift(shape: TideShape): List<State<Float>> {
  val transition = rememberInfiniteTransition(label = "tide")
  return shape.layers.map {
    val spec = tween<Float>((it.seconds * MILLIS).roundToInt(), easing = LinearEasing)
    transition.animateFloat(0f, 1f, infiniteRepeatable(spec), label = "wave")
  }
}

/** A wave twice as wide as [size], filled down to its bottom. */
private fun wavePath(crest: List<Float>, size: Size): Path =
    Path().apply {
      val width = size.width * 2
      crest.forEachIndexed { i, y ->
        val x = width * i / TIDE_STEPS
        val down = size.height * y / TIDE_BOX_HEIGHT
        if (i == 0) moveTo(x, down) else lineTo(x, down)
      }
      lineTo(width, size.height)
      lineTo(0f, size.height)
      close()
    }

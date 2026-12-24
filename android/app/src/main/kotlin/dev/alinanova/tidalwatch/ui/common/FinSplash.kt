package dev.alinanova.tidalwatch.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp

/** The web app starts its splash this far off the left edge. */
private val START = (-70).dp

/**
 * The fin that swims past once each time [count] goes up while this is shown: not when it first
 * appears, and not after a rotation. Place it at the bottom left, where it starts from. It does not
 * swim when the phone's animations are removed. Decoration: it takes no touches and says nothing.
 * It is a picture and not text, so it swims left to right in a right to left language too.
 */
@Composable
fun FinSplash(count: Int, modifier: Modifier = Modifier) {
  var seen by rememberSaveable { mutableIntStateOf(count) }
  // At 1 the swim is over, and nothing shows.
  val progress = remember { Animatable(1f) }
  val removed = animationsRemoved()
  LaunchedEffect(count) {
    // A count that is lower is a new start of the app's counting, not a splash.
    val more = count > seen
    seen = count
    if (more && !removed) {
      progress.snapTo(0f)
      progress.animateTo(1f, tween(SWIM_MILLIS, easing = LinearEasing))
    }
  }
  val screen = LocalWindowInfo.current.containerSize.width
  val fin = rememberVectorPainter(finVector(ClassicWave))
  // Moved while drawing, so that a frame composes nothing. A layer would put the fin, which says
  // nothing, in the semantics tree.
  Spacer(
      modifier.absoluteOffset(x = START).size(56.dp, 38.dp).drawBehind {
        val frame = finSwim(progress.value)
        val right = frame.screens * screen + frame.right.dp.toPx()
        translate(right, frame.down.dp.toPx()) { with(fin) { draw(size, alpha = frame.alpha) } }
      }
  )
}

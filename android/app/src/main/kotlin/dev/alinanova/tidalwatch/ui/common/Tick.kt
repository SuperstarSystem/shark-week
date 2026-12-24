package dev.alinanova.tidalwatch.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

// The three points of the tick, as parts of its box.
private const val LEFT_X = 0.15f
private const val LEFT_Y = 0.48f
private const val CORNER_X = 0.4f
private const val CORNER_Y = 0.72f
private const val RIGHT_X = 0.85f
private const val RIGHT_Y = 0.28f

/** The mark of a selected chip: there is no icon library. */
@Composable
internal fun Tick(modifier: Modifier = Modifier) {
  val color = LocalContentColor.current
  Canvas(modifier.size(FilterChipDefaults.IconSize)) {
    val corner = at(CORNER_X, CORNER_Y)
    val width = 2.dp.toPx()
    drawLine(color, at(LEFT_X, LEFT_Y), corner, width, StrokeCap.Round)
    drawLine(color, corner, at(RIGHT_X, RIGHT_Y), width, StrokeCap.Round)
  }
}

private fun DrawScope.at(x: Float, y: Float) = Offset(size.width * x, size.height * y)

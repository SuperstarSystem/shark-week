package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.model.ThemeName

/** The flag under the top bar, for the three flag themes. Decoration: it says nothing. */
@Composable
fun FlagStripe(theme: ThemeName, modifier: Modifier = Modifier) {
  val colors = flagColors(theme)
  if (colors.isEmpty()) return
  val outline = MaterialTheme.colorScheme.outlineVariant
  // Two stops for each colour give hard edges, as the web app's gradient does.
  val stripes = colors.flatMapIndexed { index, color ->
    listOf(index, index + 1).map { it.toFloat() / colors.size to color }
  }
  Spacer(
      modifier.fillMaxWidth().height(6.dp).drawBehind {
        val radius = 3.dp.toPx()
        drawRoundRect(
            Brush.horizontalGradient(*stripes.toTypedArray()),
            cornerRadius = CornerRadius(radius),
        )
        // As a CSS outline: outside the stripe, taking no space.
        val line = 1.dp.toPx()
        drawRoundRect(
            outline,
            topLeft = Offset(-line / 2, -line / 2),
            size = Size(size.width + line, size.height + line),
            cornerRadius = CornerRadius(radius + line / 2),
            style = Stroke(line),
        )
      }
  )
}

/** Left to right, as in index.html. */
private fun flagColors(theme: ThemeName): List<Color> =
    when (theme) {
      ThemeName.TRANS -> TransFlag
      ThemeName.NONBINARY -> NonbinaryFlag
      ThemeName.AGENDER -> AgenderFlag
      else -> emptyList()
    }

private val TransFlag =
    listOf(
        Color(0xff5bcefa),
        Color(0xfff5a9b8),
        Color(0xffffffff),
        Color(0xfff5a9b8),
        Color(0xff5bcefa),
    )

private val NonbinaryFlag =
    listOf(Color(0xfffcf434), Color(0xffffffff), Color(0xff9c59d1), Color(0xff2c2c2c))

private val AgenderFlag =
    listOf(
        Color(0xff000000),
        Color(0xffb9b9b9),
        Color(0xffffffff),
        Color(0xffb8f483),
        Color(0xffffffff),
        Color(0xffb9b9b9),
        Color(0xff000000),
    )

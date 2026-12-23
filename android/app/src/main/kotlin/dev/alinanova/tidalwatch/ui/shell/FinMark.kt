package dev.alinanova.tidalwatch.ui.shell

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.model.ThemeName

private const val WIDTH = 44
private const val HEIGHT = 30

private val FinColor = Color(0xff6f93ab)
private val ClassicWave = Color(0xff1f8a8a)

/** The small fin on a wave in the web app's header. Decoration: it says nothing. */
@Composable
internal fun FinMark(theme: ThemeName, modifier: Modifier = Modifier) {
  // Outside Classic the wave takes the accent, as the web app's style rule does.
  val wave = if (theme == ThemeName.CLASSIC) ClassicWave else MaterialTheme.colorScheme.primary
  Image(
      rememberVectorPainter(finVector(wave)),
      contentDescription = null,
      modifier = modifier.size(WIDTH.dp, HEIGHT.dp),
  )
}

/** The two paths of index.html's header, as they are there. */
private fun finVector(wave: Color): ImageVector =
    ImageVector.Builder(
            defaultWidth = WIDTH.dp,
            defaultHeight = HEIGHT.dp,
            viewportWidth = WIDTH.toFloat(),
            viewportHeight = HEIGHT.toFloat(),
        )
        .addPath(addPathNodes("M12 22 L21 4 Q23 12 31 22 Z"), fill = SolidColor(FinColor))
        .addPath(
            addPathNodes("M0 22 Q6 18 11 22 T22 22 T33 22 T44 22 L44 30 L0 30 Z"),
            fill = SolidColor(wave),
        )
        .build()

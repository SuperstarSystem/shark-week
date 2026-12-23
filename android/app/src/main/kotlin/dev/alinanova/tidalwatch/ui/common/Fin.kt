package dev.alinanova.tidalwatch.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private const val WIDTH = 44
private const val HEIGHT = 30

private val FinColor = Color(0xff6f93ab)

/** The wave under the fin in Classic, and in every splash. */
internal val ClassicWave = Color(0xff1f8a8a)

/** The fin on a wave: the two paths of index.html's header, as they are there. */
internal fun finVector(wave: Color): ImageVector =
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

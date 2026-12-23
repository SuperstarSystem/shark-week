package dev.alinanova.tidalwatch.ui.shell

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.ui.common.ClassicWave
import dev.alinanova.tidalwatch.ui.common.finVector

/** The small fin on a wave in the web app's header. Decoration: it says nothing. */
@Composable
internal fun FinMark(theme: ThemeName, modifier: Modifier = Modifier) {
  // Outside Classic the wave takes the accent, as the web app's style rule does.
  val wave = if (theme == ThemeName.CLASSIC) ClassicWave else MaterialTheme.colorScheme.primary
  Image(
      rememberVectorPainter(finVector(wave)),
      contentDescription = null,
      modifier = modifier.size(44.dp, 30.dp),
  )
}

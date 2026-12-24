package dev.alinanova.tidalwatch.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** The web app's card. Material's plain Card would take the web app's --soft instead. */
@Composable
fun TidalCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
  Card(
      modifier = modifier,
      colors =
          CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
      // The web app's 1px --line.
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      content = content,
  )
}

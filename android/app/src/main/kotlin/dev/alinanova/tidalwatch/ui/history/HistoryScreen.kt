package dev.alinanova.tidalwatch.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp

/** Home's and Log's margin at the sides. */
private val PAGE_MARGIN = 14.dp

/** The web app's `renderHistory`. It draws no background, so that the tide shows behind it. */
@Composable
fun HistoryScreen(
    state: HistoryState,
    onEvent: (HistoryEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  BoxWithConstraints(modifier.fillMaxSize()) {
    // On a narrow phone the cards come nearer the edges, so that seven days keep their size.
    val margin = ((maxWidth - GRID_WIDTH) / 2 - GRID_INSET).coerceIn(0.dp, PAGE_MARGIN)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
          Modifier.widthIn(max = 640.dp)
              .fillMaxWidth()
              .padding(horizontal = margin, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        MonthCard(state, onEvent, Modifier.fillMaxWidth())
        PastCard(state.past, onEvent, Modifier.fillMaxWidth())
      }
    }
  }
  HistorySheets(state, onEvent)
}

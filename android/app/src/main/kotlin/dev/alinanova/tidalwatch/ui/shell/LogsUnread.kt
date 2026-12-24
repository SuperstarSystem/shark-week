package dev.alinanova.tidalwatch.ui.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R

/**
 * What a screen of the logs shows while they cannot be read ([unread]), in place of its content.
 * The tabs are still there: Settings has "Load a backup" and "Delete everything".
 */
@Composable
fun LogsUnread(unread: Boolean, modifier: Modifier = Modifier) {
  if (unread) LogsUnreadSentence(modifier)
}

@Composable
private fun LogsUnreadSentence(modifier: Modifier = Modifier) {
  Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
    Text(
        stringResource(R.string.read_failed),
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
    )
  }
}

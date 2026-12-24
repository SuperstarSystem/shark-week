package dev.alinanova.tidalwatch.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.tips.TipsSentence
import dev.alinanova.tidalwatch.ui.common.BUTTON_HEIGHT
import dev.alinanova.tidalwatch.ui.theme.TidalCard

private const val BUSY_CONTAINER_ALPHA = 0.12f

/**
 * The web app's "Tips" card, for Home's tips slot. It draws nothing without a saved key. What
 * Claude wrote is shown as plain text: no links, no markup and nothing to select.
 */
@Composable
fun TipsCard(
    state: TipsCardState,
    onGet: () -> Unit,
    onIncludeNotes: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
  if (!state.shown) return
  TidalCard(modifier.fillMaxWidth()) {
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(
          stringResource(R.string.tips_title),
          Modifier.semantics { heading() },
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
      )
      IncludeNotesRow(state.includeNotes, onIncludeNotes)
      Button(
          onGet,
          Modifier.fillMaxWidth().heightIn(min = BUTTON_HEIGHT),
          enabled = !state.busy,
          // Material's own are too faint to read, and the words say that a request is under way.
          colors =
              ButtonDefaults.buttonColors(
                  disabledContainerColor =
                      MaterialTheme.colorScheme.primary.copy(alpha = BUSY_CONTAINER_ALPHA),
                  disabledContentColor = MaterialTheme.colorScheme.onSurface,
              ),
      ) {
        Text(stringResource(buttonWords(state)))
      }
      // A live region, so that a screen reader says what arrived without being moved there.
      if (state.tips.isNotEmpty()) {
        Text(state.tips, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
      }
      state.sentence?.let {
        Text(
            stringResource(words(it)),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
      }
    }
  }
}

/** The checkbox and its words, one thing to tap and to a screen reader. */
@Composable
private fun IncludeNotesRow(
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
  Row(
      modifier
          .fillMaxWidth()
          .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
          .heightIn(min = 48.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    // The row takes the taps.
    Checkbox(checked, onCheckedChange = null)
    Text(stringResource(R.string.tips_include_notes))
  }
}

private fun buttonWords(state: TipsCardState) =
    when {
      state.busy -> R.string.tips_thinking
      state.tips.isNotEmpty() -> R.string.tips_more
      else -> R.string.tips_get
    }

/** The web app's sentence for each case. */
internal fun words(sentence: TipsSentence) =
    when (sentence) {
      TipsSentence.WRONG_KEY -> R.string.tips_wrong_key
      TipsSentence.BUSY -> R.string.tips_busy
      TipsSentence.WENT_WRONG -> R.string.tips_went_wrong
      TipsSentence.NO_TIPS -> R.string.tips_none
      TipsSentence.NO_SUCH_MODEL -> R.string.tips_no_such_model
      TipsSentence.NOT_REACHED -> R.string.tips_not_reached
      TipsSentence.OPENING_FAILED -> R.string.tips_opening_failed
      TipsSentence.WAITING_FOR_CONNECTION -> R.string.tips_waiting
    }

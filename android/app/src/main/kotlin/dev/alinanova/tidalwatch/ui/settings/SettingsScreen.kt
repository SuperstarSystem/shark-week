package dev.alinanova.tidalwatch.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R

/**
 * The web app's `renderSettings`, in its order. It draws no background, so that the tide shows
 * behind it. [slots] holds what later parts of the app add; see [SettingsSlot] for the places.
 */
@Composable
fun SettingsScreen(
    state: SettingsState,
    onEvent: (SettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
    slots: Map<SettingsSlot, @Composable () -> Unit> = emptyMap(),
) {
  // Goes up with each delete, and what was typed but not saved, such as a key, goes with it.
  var deletes by rememberSaveable { mutableIntStateOf(0) }
  Column(
      modifier.fillMaxSize().verticalScroll(rememberScrollState()),
      horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(
        Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      ThemeCard(state.theme, onEvent)
      TideCard(state.tide, onEvent)
      key(deletes) {
        HeadsUpCard(state.headsUpDays, onEvent, extra = slots[SettingsSlot.HEADS_UP])
      }
      key(deletes) {
        GearCard(state.gear, state.selectedGear, onEvent)
        slots[SettingsSlot.TIPS]?.invoke()
      }
      slots[SettingsSlot.APP_LOCK]?.invoke()
      // Anew after a delete, so that nothing is still said of a backup from before it.
      key(deletes) { DataCard(onEvent, extra = slots[SettingsSlot.YOUR_DATA]) }
      Text(
          stringResource(R.string.settings_version, state.version),
          // On the page's own colour, so that a high tide does not run through the words.
          Modifier.background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
              .padding(horizontal = 6.dp, vertical = 2.dp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.bodyMedium,
      )
    }
  }
  if (state.askingToDelete) {
    DeleteSheet({
      if (it == SettingsEvent.DeleteConfirmed) deletes++
      onEvent(it)
    })
  }
}

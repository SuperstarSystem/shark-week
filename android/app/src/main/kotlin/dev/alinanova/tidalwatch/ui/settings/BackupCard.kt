package dev.alinanova.tidalwatch.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.backup.BackupLoaded
import dev.alinanova.tidalwatch.core.backup.BackupNote
import dev.alinanova.tidalwatch.ui.common.BUTTON_HEIGHT
import dev.alinanova.tidalwatch.ui.common.TidalOutlinedButton
import dev.alinanova.tidalwatch.ui.common.pluralWords

/**
 * The backups of the web app's "Your data" card, for [SettingsSlot.YOUR_DATA]. [onSave], [onLoad]
 * and [onChooseFolder] open Android's file screens, which are the activity's to open: it outlives
 * this card.
 */
@Composable
fun BackupCard(
    state: BackupState,
    onSave: () -> Unit,
    onLoad: () -> Unit,
    onChooseFolder: () -> Unit,
    onEvent: (BackupEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  // Kept through a rotation and while a file screen is open, and gone when another tab is opened.
  var arrived by rememberSaveable { mutableStateOf(false) }
  val latest by rememberUpdatedState(onEvent)
  LaunchedEffect(Unit) {
    if (!arrived) latest(BackupEvent.Arrived)
    arrived = true
  }
  Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    BackupButton(R.string.button_save_backup, onSave, enabled = !state.busy)
    Column {
      BackupButton(R.string.button_load_backup, onLoad, enabled = !state.busy)
      // Always there, so that a screen reader says what appears in it.
      Column(
          Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            liveRegion = LiveRegionMode.Polite
          }
      ) {
        state.sentence?.let { Sentence(it, Modifier.padding(top = 8.dp)) }
      }
    }
    AutomaticBackupsSection(state, onChooseFolder, onEvent, Modifier.padding(top = 8.dp))
  }
  BackupSheets(state.looked, onEvent)
}

@Composable
internal fun BackupButton(
    label: Int,
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
  TidalOutlinedButton(
      onClick,
      modifier.fillMaxWidth().heightIn(min = BUTTON_HEIGHT),
      enabled = enabled,
  ) {
    Text(stringResource(label))
  }
}

@Composable
private fun Sentence(sentence: BackupSentence, modifier: Modifier = Modifier) {
  Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    when (sentence) {
      BackupSentence.Saved -> SettingsNote(stringResource(R.string.backup_saved))
      BackupSentence.LockedBeforeSaving ->
          SettingsNote(stringResource(R.string.backup_locked_before_saving))
      BackupSentence.SaveFailed -> SettingsNote(stringResource(R.string.backup_save_failed))
      is BackupSentence.Loaded -> LoadedSentence(sentence)
    }
  }
}

/** How the load ended, then a line for each thing the file had that was not taken as it was. */
@Composable
private fun LoadedSentence(loaded: BackupSentence.Loaded) {
  SettingsNote(
      stringResource(
          when (loaded.how) {
            BackupLoaded.EVERYTHING -> R.string.backup_loaded
            BackupLoaded.SETTINGS_NOT_LOADED -> R.string.backup_settings_not_loaded
            BackupLoaded.NOTHING_CHANGED -> R.string.backup_nothing_changed
          }
      )
  )
  for (note in loaded.notes) {
    if (note.saidAfter(loaded.how)) {
      SettingsNote(pluralWords(wordsOf(note.kind), note.count, note.count))
    }
  }
}

/** Nothing is said of what the file held if it did not arrive. */
private fun BackupNote.saidAfter(how: BackupLoaded) =
    when (how) {
      BackupLoaded.EVERYTHING -> true
      BackupLoaded.SETTINGS_NOT_LOADED -> kind != BackupNote.Kind.BAD_SETTING
      BackupLoaded.NOTHING_CHANGED -> false
    }

private fun wordsOf(kind: BackupNote.Kind) =
    when (kind) {
      BackupNote.Kind.BAD_START -> R.plurals.backup_bad_starts
      BackupNote.Kind.BAD_DAY -> R.plurals.backup_bad_days
      BackupNote.Kind.BAD_END -> R.plurals.backup_bad_ends
      BackupNote.Kind.DOUBLE_START -> R.plurals.backup_double_starts
      BackupNote.Kind.DOUBLE_DAY -> R.plurals.backup_double_days
      BackupNote.Kind.UNKNOWN_FLOW -> R.plurals.backup_unknown_flows
      BackupNote.Kind.BAD_SYMPTOMS -> R.plurals.backup_bad_symptoms
      BackupNote.Kind.BAD_NOTE -> R.plurals.backup_bad_notes
      BackupNote.Kind.LONG_NOTE -> R.plurals.backup_long_notes
      BackupNote.Kind.BAD_NOT_START -> R.plurals.backup_bad_not_starts
      BackupNote.Kind.BAD_SETTING -> R.plurals.backup_bad_settings
    }

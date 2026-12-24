package dev.alinanova.tidalwatch.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.alinanova.tidalwatch.R
import dev.alinanova.tidalwatch.core.backup.AUTO_BACKUP_KEEP
import dev.alinanova.tidalwatch.core.backup.BackupCardState
import dev.alinanova.tidalwatch.ui.common.dateWithYear
import dev.alinanova.tidalwatch.ui.common.englishPluralResource

/** "Automatic backups": what they do, where they go, and the buttons that change that. */
@Composable
internal fun AutomaticBackupsSection(
    state: BackupState,
    onChooseFolder: () -> Unit,
    onEvent: (BackupEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
  Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
        stringResource(R.string.backup_auto_title),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
    )
    SettingsNote(stringResource(R.string.backup_auto_about))
    SettingsNote(
        englishPluralResource(R.plurals.backup_auto_kept, AUTO_BACKUP_KEEP, AUTO_BACKUP_KEEP)
    )
    Where(state.automatic)
    BackupButton(R.string.button_choose_folder, onChooseFolder, enabled = !state.busy)
    if (state.automatic != BackupCardState.Off) {
      BackupButton(
          R.string.button_turn_off_backups,
          { onEvent(BackupEvent.TurnOffTapped) },
          enabled = !state.busy,
      )
    }
    // Always there, so that a screen reader says what appears in it.
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
          liveRegion = LiveRegionMode.Polite
        }
    ) {
      if (state.folderRefused) SettingsNote(stringResource(R.string.backup_folder_refused))
    }
  }
}

/** Off, the folder and the day of its last backup, or that the folder is gone. */
@Composable
private fun Where(automatic: BackupCardState) {
  val style = MaterialTheme.typography.bodyMedium
  when (automatic) {
    BackupCardState.Off -> Text(stringResource(R.string.backup_auto_off), style = style)
    BackupCardState.FolderGone -> Text(stringResource(R.string.backup_folder_gone), style = style)
    is BackupCardState.On ->
        Column {
          Text(automatic.folder, style = style)
          val locale = LocalConfiguration.current.locales[0]
          SettingsNote(
              automatic.lastOn?.let {
                stringResource(R.string.backup_last_on, dateWithYear(it, locale))
              } ?: stringResource(R.string.backup_none_yet)
          )
        }
  }
}

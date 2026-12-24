package dev.alinanova.tidalwatch.core.backup

import java.time.LocalDate

/**
 * What the "Your data" card shows of automatic backups. It is in :core because the ui package may
 * not import the backup package of :app.
 */
sealed interface BackupCardState {
  data object Off : BackupCardState

  /** Backups go to [folder]. [lastOn] is null until the first one is written. */
  data class On(val folder: String, val lastOn: LocalDate?) : BackupCardState

  /** The chosen folder can no longer be reached. */
  data object FolderGone : BackupCardState
}

package dev.alinanova.tidalwatch.di

import android.net.Uri
import dev.alinanova.tidalwatch.core.backup.BackupLoaded
import dev.alinanova.tidalwatch.core.backup.BackupLooked

// What the screens are given of the backups: they may not use the backup package themselves.
//
// The answer of a file screen can come to a process that was only just started. So a delete that
// was cut short is finished first: run later, it would take what was just loaded with it.

/** Saves a backup into [document]; true when it is saved. */
suspend fun AppContainer.saveBackup(document: Uri): Boolean {
  finishCutShortDelete()
  return backups.save(document)
}

/** What [document] holds, or why it is refused. Nothing on the phone changes. */
suspend fun AppContainer.lookAtBackup(document: Uri): BackupLooked = backups.look(document)

/** Replaces the logs and the settings with those of [looked]. */
suspend fun AppContainer.loadBackup(looked: BackupLooked.Holds): BackupLoaded {
  finishCutShortDelete()
  return backups.load(looked)
}

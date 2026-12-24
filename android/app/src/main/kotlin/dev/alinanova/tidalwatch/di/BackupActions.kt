package dev.alinanova.tidalwatch.di

import android.net.Uri
import dev.alinanova.tidalwatch.core.backup.BackupCardState
import dev.alinanova.tidalwatch.core.backup.BackupLoaded
import dev.alinanova.tidalwatch.core.backup.BackupLooked
import dev.alinanova.tidalwatch.ui.common.Failure
import kotlinx.coroutines.flow.Flow

// What the screens are given of the backups: they may not use the backup package themselves.
//
// The answer of a file screen can come to a process that was only just started. So a delete that
// was cut short is finished first: run later, it would take what was just loaded with it.

/** Saves a backup into [document]; true when it is saved. */
suspend fun AppContainer.saveBackup(document: Uri): Boolean {
  finishCutShortDelete()
  return backups.save(document)
}

/** A place to save that is not used: the empty file made for it is removed. */
suspend fun AppContainer.dropBackupPlace(document: Uri) = backups.dropPlace(document)

/** What the card shows of automatic backups. */
val AppContainer.automaticBackupCard: Flow<BackupCardState>
  get() = automaticBackups.card

/** Looks whether the backup folder still answers. */
suspend fun AppContainer.lookAtBackupFolder() = automaticBackups.lookAtFolder()

/** Automatic backups go to [tree] from now on; false when it cannot be used. */
suspend fun AppContainer.chooseBackupFolder(tree: Uri): Boolean {
  finishCutShortDelete()
  return automaticBackups.choose(tree)
}

/** "Turn off". */
suspend fun AppContainer.turnOffAutomaticBackups() {
  finishCutShortDelete()
  // A change that cannot be kept is said like any other save that fails.
  if (!automaticBackups.turnOff()) failures.say(Failure.SAVE)
}

/** What [document] holds, or why it is refused. Nothing on the phone changes. */
suspend fun AppContainer.lookAtBackup(document: Uri): BackupLooked = backups.look(document)

/** Replaces the logs and the settings with those of [looked]. */
suspend fun AppContainer.loadBackup(looked: BackupLooked.Holds): BackupLoaded {
  finishCutShortDelete()
  return backups.load(looked)
}

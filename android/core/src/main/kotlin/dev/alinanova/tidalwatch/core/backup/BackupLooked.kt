package dev.alinanova.tidalwatch.core.backup

import java.time.LocalDate

/** The largest file that is read as a backup: it is held in memory several times over. */
const val MAX_BACKUP_BYTES: Int = 16 * 1024 * 1024

/** How much a backup holds, for the question before it is loaded. */
data class BackupSummary(val sharkWeeks: Int, val loggedDays: Int)

fun backupSummary(data: BackupData): BackupSummary =
    BackupSummary(data.history.sharkWeeks.size, data.history.logs.size)

/**
 * What a file that was looked at holds, or why it was refused. It is in :core because the ui
 * package may not import the backup package of :app.
 */
sealed interface BackupLooked {
  /** A backup that can be loaded. [notes] and [savedOn] are as in [BackupRead.Ok]. */
  data class Holds(
      val data: BackupData,
      val notes: List<BackupNote>,
      val savedOn: LocalDate?,
  ) : BackupLooked {
    val summary: BackupSummary
      get() = backupSummary(data)

    /** Says nothing of what was logged. */
    override fun toString() = "Holds"
  }

  data object NotABackup : BackupLooked

  data object TooNew : BackupLooked

  data object TooBig : BackupLooked

  data object Unreadable : BackupLooked
}

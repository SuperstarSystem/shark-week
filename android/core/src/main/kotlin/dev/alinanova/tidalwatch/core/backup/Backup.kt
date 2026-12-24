package dev.alinanova.tidalwatch.core.backup

import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import java.time.LocalDate

/** What a backup holds. Nothing bound to one phone, such as the API key, is ever part of it. */
data class BackupData(val history: History, val settings: Settings)

/** What reading a file as a backup gave. */
sealed interface BackupRead {
  /**
   * The file was a backup. [notes] say what of it did not come through as it was. [savedOn] is the
   * day the file says it was saved: the web app's files do not say.
   */
  data class Ok(
      val data: BackupData,
      val notes: List<BackupNote>,
      val savedOn: LocalDate? = null,
  ) : BackupRead

  /** The file is not a backup of this app or of the web app. */
  data object NotABackup : BackupRead

  /** The file was written by a newer version of the app, in a shape this one does not know. */
  data class TooNew(val version: Int) : BackupRead
}

/** How many things of one [kind] were dropped or changed on the way in. */
data class BackupNote(val kind: Kind, val count: Int) {
  enum class Kind {
    /** A shark week dropped because its start is not a date. */
    BAD_START,
    /** A day dropped because its date is not a date or it could not be read. */
    BAD_DAY,
    /** An end dropped: it is not a date, or its start is not there. */
    BAD_END,
    /** A shark week listed more than once with different last days: the last one is kept. */
    DOUBLE_START,
    /** A day listed more than once with different logs: the last one is kept. */
    DOUBLE_DAY,
    /** A day whose flow word is not known, so its flow is not logged. */
    UNKNOWN_FLOW,
    /** A day whose symptoms, or some of them, could not be read. */
    BAD_SYMPTOMS,
    /** A day whose note is not a text, so it has none. */
    BAD_NOTE,
    /** A note longer than the app keeps, so its end is left out. */
    LONG_NOTE,
    /** A "that was no start" dropped because it is not a date. */
    BAD_NOT_START,
    /** A setting that was not as it should be, and was put right. */
    BAD_SETTING,
  }
}

/** The name the web app gives a backup saved on [savedOn]. */
fun backupFileName(savedOn: LocalDate): String = "tidal-watch-backup-$savedOn.json"

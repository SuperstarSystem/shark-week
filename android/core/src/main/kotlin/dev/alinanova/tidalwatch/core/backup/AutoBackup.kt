package dev.alinanova.tidalwatch.core.backup

import java.security.MessageDigest
import java.time.LocalDate

/** How many automatic backups are kept in the folder. */
const val AUTO_BACKUP_KEEP: Int = 5

/** Stands in for the day of saving in [backupMark], so that the day alone changes nothing. */
private val NO_DAY = LocalDate.of(2000, 1, 1)

/**
 * What tells whether [data] has changed since the last automatic backup. The days of the last
 * heads-up and check-in are left out: reminders change them by themselves, and a quiet week must
 * not push out older backups with copies of the same logs.
 */
fun backupMark(data: BackupData): String {
  val settings = data.settings.copy(lastNotified = null, lastCheckin = null)
  val text = writeBackup(data.copy(settings = settings), NO_DAY)
  return MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray()).joinToString("") {
    "%02x".format(it)
  }
}

private val AUTO_NAME = Regex("tidal-watch-auto-(.*)\\.json")

/**
 * The name of the automatic backup of [date]. It is not the name of a backup saved by hand, so that
 * one saved into the same folder is never taken for an old automatic one.
 */
fun autoBackupFileName(date: LocalDate): String = "tidal-watch-auto-$date.json"

/**
 * The date in [name] if it is exactly the name of an automatic backup, else null. Only a file that
 * passes this is ever written over or removed.
 */
fun autoBackupDate(name: String): LocalDate? =
    dateOrNull(AUTO_NAME.matchEntire(name)?.groupValues?.get(1))

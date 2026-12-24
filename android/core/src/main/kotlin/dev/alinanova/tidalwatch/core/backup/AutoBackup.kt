package dev.alinanova.tidalwatch.core.backup

import java.time.LocalDate

/** How many automatic backups are kept in the folder. */
const val AUTO_BACKUP_KEEP: Int = 5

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

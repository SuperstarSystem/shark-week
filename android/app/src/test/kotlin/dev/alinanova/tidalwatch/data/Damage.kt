package dev.alinanova.tidalwatch.data

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import java.io.File
import java.io.RandomAccessFile
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.robolectric.RuntimeEnvironment

internal val RUBBISH = "made up: this is no database. ".repeat(400).toByteArray()

private const val MADE_UP_DAYS = 1_500L

/** Enough made-up days that the logs fill many pages of the file. */
internal val LONG_HISTORY: History =
    LocalDate.parse("2020-01-01").let { first ->
      History(
          sharkWeeks = listOf(SharkWeek(first, null)),
          logs =
              (0 until MADE_UP_DAYS).associate {
                val day = first.plusDays(it)
                day to DayLog(day, FlowLevel.LIGHT, emptyList(), "made up note ".repeat(12))
              },
      )
    }

internal fun databaseFile(part: String = ""): File =
    File(RuntimeEnvironment.getApplication().getDatabasePath(DATABASE_NAME).path + part)

internal fun inNoBackup(name: String) =
    File(RuntimeEnvironment.getApplication().noBackupFilesDir, name)

/** What has been set aside, by name. */
internal fun setAsideFiles(): List<String> = inNoBackup(SET_ASIDE_FOLDER).list().orEmpty().sorted()

/** Puts rubbish where the database should be. */
internal fun writeRubbishDatabase() {
  databaseFile().parentFile!!.mkdirs()
  databaseFile().writeBytes(RUBBISH)
}

/**
 * A real database of [LONG_HISTORY], whole and closed, then damaged from the middle of the file on.
 * Its header, its schema and Room's own table stay good, so it opens, and only a query of the logs
 * meets the damage. Gives back the damaged bytes.
 */
internal fun writeDatabaseWithADamagedPage(): ByteArray {
  runBlocking { withDatabase { RoomLogRepository(it).replaceAll(LONG_HISTORY) } }
  check(!databaseFile("-wal").exists() || databaseFile("-wal").length() == 0L)
  RandomAccessFile(databaseFile(), "rw").use { file ->
    file.seek(16)
    val pageSize = file.readUnsignedShort()
    val pages = file.length() / pageSize
    check(pages > 20) { "only $pages pages" }
    file.seek(pages / 2 * pageSize)
    file.write(ByteArray(((pages - pages / 2) * pageSize).toInt()) { 0x5a })
  }
  return databaseFile().readBytes()
}

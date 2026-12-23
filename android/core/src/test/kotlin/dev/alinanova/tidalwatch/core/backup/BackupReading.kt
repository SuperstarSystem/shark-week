package dev.alinanova.tidalwatch.core.backup

import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf

/** The file read as a backup; fails if it is not one. */
fun readOk(text: String): BackupRead.Ok =
    assertInstanceOf(BackupRead.Ok::class.java, readBackup(text))

/** A web app file with one start and these other fields, written as JSON. */
fun version1(
    starts: String = """["2025-03-01"]""",
    ends: String = "{}",
    logs: String = "{}",
    settings: String = "{}",
): String = """{"starts": $starts, "ends": $ends, "logs": $logs, "settings": $settings}"""

/** A file of this app with these lists, written as JSON. */
fun version2(
    sharkWeeks: String = "[]",
    days: String = "[]",
    notStart: String = "[]",
    settings: String = "{}",
): String =
    """{"format": "tidal-watch-backup", "version": 2, "savedOn": "2025-05-01",
       "sharkWeeks": $sharkWeeks, "days": $days, "notStart": $notStart, "settings": $settings}"""

fun note(kind: BackupNote.Kind, count: Int = 1): BackupNote = BackupNote(kind, count)

fun assertNotes(text: String, vararg notes: BackupNote) =
    assertEquals(notes.toList(), readOk(text).notes, text)

fun day(date: String): LocalDate = LocalDate.parse(date)

/** The web app file that android/tools/golden/generate.mjs wrote. */
fun webSample(): String {
  val resource = checkNotNull(object {}.javaClass.getResource("/golden/backup-v1.json"))
  return Json.parseToJsonElement(resource.readText()).jsonObject.getValue("backup").toString()
}

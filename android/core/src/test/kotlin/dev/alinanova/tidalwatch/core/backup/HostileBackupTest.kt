package dev.alinanova.tidalwatch.core.backup

import dev.alinanova.tidalwatch.core.model.Settings
import kotlin.random.Random
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private const val FAR_TOO_DEEP = 200_000

/** A file is whatever somebody made it: reading one gives a result and never throws. */
class HostileBackupTest {
  @Test
  fun aFileNestedFarTooDeepIsNotABackup() {
    val lists = "[".repeat(FAR_TOO_DEEP) + "]".repeat(FAR_TOO_DEEP)
    val objects = """{"a":""".repeat(FAR_TOO_DEEP) + "1" + "}".repeat(FAR_TOO_DEEP)
    val texts =
        listOf(
            lists,
            objects,
            "[".repeat(FAR_TOO_DEEP),
            """{"starts": [], "x": $lists}""",
            """{"starts": [], "x": $objects}""",
            // A quote after a backslash does not end a string; one after two does.
            """{"starts": [], "a": "\\", "x": $lists}""",
        )
    for (text in texts) assertEquals(BackupRead.NotABackup, readBackup(text))
  }

  @Test
  fun bracketsInsideTextsDoNotCountAsNesting() {
    val note = "\\\"" + "[{".repeat(1000)
    val read = readOk(version1(logs = """{"2025-03-01": {"note": "$note"}}"""))

    assertEquals(1, read.data.history.logs.size)
  }

  @Test
  fun hugeNumbersAndOddTypesEverywhereStillGiveAResult() {
    val odd =
        listOf(
            "null",
            "true",
            "-1",
            "1e999999999",
            "9".repeat(10_000),
            """""""",
            """"text"""",
            "[]",
            "{}",
            "[null, [], {}, 1]",
            """{"a": null}""",
        )
    for (value in odd) {
      readOk(version1(ends = value, logs = value, settings = value))
      readOk(version1(starts = "[$value]", ends = """{"2025-03-01": $value}"""))
      readOk(version1(logs = """{"2025-03-01": $value}"""))
      readOk(
          version1(
              logs = """{"2025-03-01": {"flow": $value, "symptoms": $value, "note": $value}}"""
          )
      )
      readOk(version2(sharkWeeks = """[$value, {"start": $value, "end": $value}]"""))
      readOk(version2(days = """[$value, {"date": $value}]""", notStart = value, settings = value))
      for (name in SETTING_NAMES) readOk(version1(settings = """{"$name": $value}"""))
      readBackup("""{"format": $value, "version": 2}""")
      readBackup("""{"format": "tidal-watch-backup", "version": $value}""")
    }
  }

  @Test
  fun aListThatHasTheWrongShapeIsNoted() {
    assertNotes(version1(ends = "[1]"), note(BackupNote.Kind.BAD_END))
    assertNotes(version1(logs = "[1]"), note(BackupNote.Kind.BAD_DAY))
    assertNotes(version1(ends = "null", logs = "null"))
  }

  @Test
  fun aStartListedTwiceCountsOnce() {
    val read = readOk(version1(starts = """["2025-03-01", "2025-03-01"]"""))

    assertEquals(listOf(day("2025-03-01")), read.data.history.starts)
    assertEquals(Settings(), read.data.settings)
  }

  @Test
  fun everyCutOfAFileGivesNotABackup() {
    for (text in listOf(webSample(), writeBackup(readOk(webSample()).data, day("2025-05-01")))) {
      val whole = text.trimEnd()
      for (end in 0 until whole.length) {
        assertEquals(BackupRead.NotABackup, readBackup(whole.substring(0, end)), "cut at $end")
      }
    }
  }

  @Test
  fun randomDamageNeverThrows() {
    val random = Random(SEED)
    val whole = writeBackup(readOk(webSample()).data, day("2025-05-01"))
    var refused = 0
    repeat(DAMAGED_FILES) {
      val text = StringBuilder(if (it % 2 == 0) whole else webSample())
      repeat(random.nextInt(1, 4)) {
        val at = random.nextInt(text.length)
        when (random.nextInt(3)) {
          0 -> text.setCharAt(at, PIECES.random(random))
          1 -> text.insert(at, PIECES.random(random))
          else -> text.deleteCharAt(at)
        }
      }
      if (readBackup(text.toString()) == BackupRead.NotABackup) refused++
    }
    // Damage of both kinds was tried: what breaks a file and what a file gets over.
    assertTrue(refused in 1 until DAMAGED_FILES, "$refused")
  }

  @Test
  fun aResultSaysNothingOfAFileItRefuses() {
    val result = readBackup("""{"starts": ["private words" """)

    assertFalse("private" in result.toString())
  }

  private companion object {
    const val SEED = 6722
    const val DAMAGED_FILES = 4000
    const val PIECES = """{}[]",:0123456789-.eEtruefalsn\ """
    val SETTING_NAMES =
        listOf(
            "headsUp",
            "notify",
            "lastNotified",
            "checkin",
            "lastCheckin",
            "gear",
            "customGear",
            "customSymptoms",
            "model",
            "includeNotes",
            "autoTips",
            "theme",
            "tide",
            "notStart",
        )
  }
}

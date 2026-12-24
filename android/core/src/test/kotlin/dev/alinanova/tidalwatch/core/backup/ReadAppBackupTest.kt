package dev.alinanova.tidalwatch.core.backup

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.SharkWeek
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The same tolerance for this app's own files (version 2), which list weeks and days. */
class ReadAppBackupTest {
  @Test
  fun badWeeksAreDroppedOrLoseTheirEnd() {
    val weeks =
        """[{"start": "2025-03-01", "end": "2025-03-06"}, {"start": "2025-04-01", "end": ""},
            {"start": "2025-05-01"}, {"start": "2025-06-01", "end": "2025-06-31"},
            {"start": "2025-07-01", "end": 4}, {"start": "2026-02-31", "end": "2026-03-04"},
            {"end": "2025-03-06"}, "2025-08-01", null]"""

    val read = readOk(version2(sharkWeeks = weeks))

    assertEquals(
        listOf(
            SharkWeek(day("2025-03-01"), day("2025-03-06")),
            SharkWeek(day("2025-04-01"), null),
            SharkWeek(day("2025-05-01"), null),
            SharkWeek(day("2025-06-01"), null),
            SharkWeek(day("2025-07-01"), null),
        ),
        read.data.history.sharkWeeks,
    )
    assertEquals(
        listOf(note(BackupNote.Kind.BAD_START, 4), note(BackupNote.Kind.BAD_END, 2)),
        read.notes,
    )
  }

  @Test
  fun badDaysAreDroppedAndUnknownFlowsNoted() {
    val days =
        """[{"date": "2025-03-01", "flow": "flood", "symptoms": ["cramps", 2], "note": 3},
            {"date": "2025-03-02", "flow": null, "note": "calm"},
            {"date": "2025-03-03", "flow": "", "symptoms": [], "note": ""},
            {"date": "2025-02-31", "flow": "light"}, {"flow": "light"}, "2025-03-04", 5]"""

    val read = readOk(version2(days = days))

    assertEquals(
        listOf(
            DayLog(day("2025-03-01"), null, listOf("cramps"), ""),
            DayLog(day("2025-03-02"), null, emptyList(), "calm"),
        ),
        read.data.history.logs.values.toList(),
    )
    assertEquals(
        listOf(
            note(BackupNote.Kind.BAD_DAY, 4),
            note(BackupNote.Kind.UNKNOWN_FLOW),
            note(BackupNote.Kind.BAD_SYMPTOMS),
            note(BackupNote.Kind.BAD_NOTE),
        ),
        read.notes,
    )
  }

  @Test
  fun aSymptomListedTwiceCountsOnceAndTheOrderStays() {
    val days = """[{"date": "2025-03-01", "symptoms": ["tired", "cramps", "tired"]}]"""
    val logs = """{"2025-03-01": {"symptoms": ["tired", "cramps", "tired"]}}"""

    for (text in listOf(version2(days = days), version1(logs = logs))) {
      val read = readOk(text)
      assertEquals(listOf("tired", "cramps"), read.data.history.logs.values.single().symptoms, text)
      assertEquals(emptyList<BackupNote>(), read.notes, text)
    }
  }

  @Test
  fun aDateListedTwiceCountsOnceAndTheLastWins() {
    val weeks =
        """[{"start": "2025-03-01", "end": "2025-03-04"}, {"start": "2025-03-01", "end": "2025-03-06"}]"""
    val days =
        """[{"date": "2025-03-01", "flow": "light"}, {"date": "2025-03-01", "flow": "heavy"}]"""

    val read = readOk(version2(sharkWeeks = weeks, days = days))
    val history = read.data.history

    assertEquals(listOf(SharkWeek(day("2025-03-01"), day("2025-03-06"))), history.sharkWeeks)
    assertEquals(listOf(FlowLevel.HEAVY), history.logs.values.map { it.flow })
    assertEquals(
        listOf(note(BackupNote.Kind.DOUBLE_START), note(BackupNote.Kind.DOUBLE_DAY)),
        read.notes,
    )
  }

  @Test
  fun entriesListedTwiceThatDifferAreCounted() {
    val weeks =
        """[{"start": "2025-03-01", "end": "2025-03-04"}, {"start": "2025-03-01", "end": null},
            {"start": "2025-03-01", "end": "2025-03-06"}, {"start": "2025-04-01", "end": null},
            {"start": "2025-04-01", "end": "2025-04-05"}]"""
    val days =
        """[{"date": "2025-03-01", "flow": "light"}, {"date": "2025-03-01", "note": "calm"},
            {"date": "2025-03-01", "flow": "heavy"}]"""

    assertNotes(
        version2(sharkWeeks = weeks, days = days),
        note(BackupNote.Kind.DOUBLE_START, 2),
        note(BackupNote.Kind.DOUBLE_DAY),
    )
  }

  @Test
  fun entriesListedTwiceThatAreTheSameLoseNothing() {
    val weeks =
        """[{"start": "2025-03-01", "end": "2025-03-04"}, {"start": "2025-03-01", "end": "2025-03-04"}]"""
    val days =
        """[{"date": "2025-03-01", "flow": "light"}, {"date": "2025-03-01", "flow": "light"}]"""

    assertNotes(version2(sharkWeeks = weeks, days = days))
  }

  @Test
  fun notStartDropsBadDatesAndAnythingButAListIsNoted() {
    val read = readOk(version2(notStart = """["2025-02-14", "never", 1]"""))

    assertEquals(setOf(day("2025-02-14")), read.data.history.notStart)
    assertEquals(listOf(note(BackupNote.Kind.BAD_NOT_START, 2)), read.notes)
    assertNotes(version2(notStart = """{"a": 1}"""), note(BackupNote.Kind.BAD_SETTING))
    assertNotes(version2(notStart = "null"))
  }

  @Test
  fun missingAndUnknownFieldsAreFine() {
    val text =
        """{"format": "tidal-watch-backup", "version": 2, "sharkWeeks": [], "days": [], "new": {}}"""

    val read = readOk(text)

    assertEquals(Settings(), read.data.settings)
    assertEquals(emptyList<BackupNote>(), read.notes)
  }
}

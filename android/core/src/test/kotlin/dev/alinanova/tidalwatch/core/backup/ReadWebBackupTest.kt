package dev.alinanova.tidalwatch.core.backup

import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.model.ThemeName
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Reading the web app's files (version 1). */
class ReadWebBackupTest {
  @Test
  fun aWholeFileOfTheWebAppLoads() {
    val read = readOk(webSample())

    assertEquals(emptyList<BackupNote>(), read.notes)
    assertEquals(SAMPLE_HISTORY, read.data.history)
    assertEquals(SAMPLE_SETTINGS, read.data.settings)
  }

  @Test
  fun daysWithOnlySymptomsOrANoteGiveNoNotes() {
    val logs =
        """{"2025-03-01": {"flow": "", "symptoms": ["cramps"], "note": ""},
            "2025-03-02": {"flow": "", "symptoms": [], "note": "calm"},
            "2025-03-03": {"flow": null, "symptoms": ["nausea"]},
            "2025-03-04": {"symptoms": ["nausea"]}}"""

    val read = readOk(version1(logs = logs))

    assertEquals(emptyList<BackupNote>(), read.notes)
    assertEquals(4, read.data.history.logs.size)
    assertTrue(read.data.history.logs.values.all { it.flow == null })
  }

  @Test
  fun theKeyTheLockAndSavedTipsAreNeverRead() {
    val settings =
        """{"apiKey": "fake-fake-fake", "lock": {"on": true, "salt": "fake-salt", "hash": "fake-hash"},
            "bio": {"on": true, "credId": "fake-id"}, "autoTipsDate": "2025-04-30",
            "lastTips": {"date": "2025-04-30", "text": "made-up tips"}}"""
    val text = version1(settings = settings).dropLast(1) + """, "apiKey": "fake-fake-fake"}"""

    val read = readOk(text)

    assertEquals(Settings(), read.data.settings)
    assertEquals(emptyList<BackupNote>(), read.notes)
    val everything = read.toString() + writeBackup(read.data, day("2025-05-01"))
    for (secret in listOf("fake-fake", "fake-salt", "fake-hash", "fake-id", "made-up tips")) {
      assertFalse(secret in everything, secret)
    }
  }

  @Test
  fun aKeyOfTheWrongTypeIsNotNotedEither() {
    val settings = """{"apiKey": 5, "lock": "on", "bio": [], "lastTips": 1, "autoTipsDate": {}}"""

    assertNotes(version1(settings = settings))
  }

  @Test
  fun aFileWithOnlyStartsGivesTheDefaults() {
    val read = readOk("""{"starts": []}""")

    assertEquals(History(), read.data.history)
    assertEquals(Settings(), read.data.settings)
    assertEquals(emptyList<BackupNote>(), read.notes)
  }

  @Test
  fun startsThatAreNotDatesAreDropped() {
    val starts =
        """["2025-03-01", "2026-02-31", "2026-2-03", "+12025-01-01", "2025-03-01T00:00", "",
            null, 20250301, ["2025-04-01"], "2024-02-29"]"""

    val read = readOk(version1(starts = starts))

    assertEquals(listOf(day("2024-02-29"), day("2025-03-01")), read.data.history.starts)
    assertEquals(listOf(note(BackupNote.Kind.BAD_START, 8)), read.notes)
  }

  @Test
  fun logsUnderSomethingThatIsNotADateAreDropped() {
    val logs =
        """{"2026-02-31": {"flow": "light"}, "yesterday": {"flow": "light"},
            "2025-03-02": {"flow": "light"}}"""

    val read = readOk(version1(logs = logs))

    assertEquals(setOf(day("2025-03-02")), read.data.history.logs.keys)
    assertEquals(listOf(note(BackupNote.Kind.BAD_DAY, 2)), read.notes)
  }

  @Test
  fun logEntriesThatAreNotObjectsAreDropped() {
    val logs = """{"2025-03-02": "heavy", "2025-03-03": null, "2025-03-04": [], "2025-03-05": 4}"""

    val read = readOk(version1(logs = logs))

    assertTrue(read.data.history.logs.isEmpty())
    assertEquals(listOf(note(BackupNote.Kind.BAD_DAY, 4)), read.notes)
  }

  @Test
  fun endsForMissingStartsAndEndsThatAreNotDatesAreDropped() {
    val starts = """["2025-03-01", "2025-04-01", "2025-05-01"]"""
    val ends =
        """{"2025-03-01": "2025-03-06", "2025-04-01": "2025-04-31", "2025-05-01": 7,
            "2025-06-01": "2025-06-06", "soon": "2025-06-06"}"""

    val read = readOk(version1(starts = starts, ends = ends))

    assertEquals(
        listOf(
            SharkWeek(day("2025-03-01"), day("2025-03-06")),
            SharkWeek(day("2025-04-01"), null),
            SharkWeek(day("2025-05-01"), null),
        ),
        read.data.history.sharkWeeks,
    )
    assertEquals(listOf(note(BackupNote.Kind.BAD_END, 4)), read.notes)
  }

  @Test
  fun anEmptyOrNullEndIsNoEnd() {
    val ends = """{"2025-03-01": "", "2025-04-01": null}"""

    val read = readOk(version1(ends = ends))

    assertEquals(listOf(SharkWeek(day("2025-03-01"), null)), read.data.history.sharkWeeks)
    assertEquals(emptyList<BackupNote>(), read.notes)
  }

  @Test
  fun anEndThatMakesNoSenseIsKept() {
    val read = readOk(version1(ends = """{"2025-03-01": "2025-01-01"}"""))

    assertEquals(day("2025-01-01"), read.data.history.sharkWeeks.single().end)
    assertEquals(emptyList<BackupNote>(), read.notes)
  }

  @Test
  fun anUnknownFlowWordKeepsTheDayWithoutFlow() {
    val logs =
        """{"2025-03-01": {"flow": "flood", "symptoms": ["cramps"]},
            "2025-03-02": {"flow": 3, "note": "calm"},
            "2025-03-03": {"flow": "Heavy"}}"""

    val read = readOk(version1(logs = logs))

    assertEquals(
        mapOf(
            day("2025-03-01") to DayLog(day("2025-03-01"), null, listOf("cramps"), ""),
            day("2025-03-02") to DayLog(day("2025-03-02"), null, emptyList(), "calm"),
        ),
        read.data.history.logs,
    )
    // The third day had nothing else, so all of it is gone.
    assertEquals(
        listOf(note(BackupNote.Kind.BAD_DAY), note(BackupNote.Kind.UNKNOWN_FLOW, 2)),
        read.notes,
    )
  }

  @Test
  fun aDayWithNothingInItIsDroppedSilently() {
    val logs =
        """{"2025-03-01": {}, "2025-03-02": {"flow": "", "symptoms": [], "note": ""},
            "2025-03-03": {"flow": "none"}}"""

    val read = readOk(version1(logs = logs))

    assertEquals(setOf(day("2025-03-03")), read.data.history.logs.keys)
    assertEquals(emptyList<BackupNote>(), read.notes)
  }

  @Test
  fun symptomsAndNotesOfTheWrongTypeAreLeftOut() {
    val logs =
        """{"2025-03-01": {"flow": "light", "symptoms": "cramps", "note": 5},
            "2025-03-02": {"symptoms": [1, "nausea", null, {"a": "b"}, ["c"]], "note": ["x"]}}"""

    val read = readOk(version1(logs = logs))

    assertEquals(
        listOf(
            DayLog(day("2025-03-01"), FlowLevel.LIGHT, emptyList(), ""),
            DayLog(day("2025-03-02"), null, listOf("nausea"), ""),
        ),
        read.data.history.logs.values.toList(),
    )
    assertEquals(
        listOf(note(BackupNote.Kind.BAD_SYMPTOMS, 2), note(BackupNote.Kind.BAD_NOTE, 2)),
        read.notes,
    )
  }

  @Test
  fun notStartComesFromTheSettingsAndBadDatesAreDropped() {
    val settings = """{"notStart": ["2025-02-14", "2025-02-30", 4, null]}"""

    val read = readOk(version1(settings = settings))

    assertEquals(setOf(day("2025-02-14")), read.data.history.notStart)
    assertEquals(listOf(note(BackupNote.Kind.BAD_NOT_START, 3)), read.notes)
  }

  @Test
  fun aDayWithNothingButDamageIsSaidToBeLeftOut() {
    val logs =
        """{"2025-03-01": {"symptoms": "cramps"}, "2025-03-02": {"symptoms": [5]},
            "2025-03-03": {"note": 5}, "2025-03-04": {"flow": "flood", "note": {}}}"""

    val read = readOk(version1(logs = logs))

    assertTrue(read.data.history.logs.isEmpty())
    assertEquals(listOf(note(BackupNote.Kind.BAD_DAY, 4)), read.notes)
  }

  @Test
  fun symptomsAndNotesThatAreBlankAreNoDamage() {
    val logs =
        """{"2025-03-01": {"flow": "light", "symptoms": null, "note": null},
            "2025-03-02": {"flow": "light", "symptoms": "", "note": ""}}"""

    assertNotes(version1(logs = logs))
  }

  @Test
  fun aStartListedTwiceInAWebFileLosesNothing() {
    val starts = """["2025-03-01", "2025-03-01"]"""

    assertNotes(version1(starts = starts, ends = """{"2025-03-01": "2025-03-05"}"""))
  }

  @Test
  fun unknownFieldsAreIgnored() {
    val logs = """{"2025-03-01": {"flow": "light", "mood": {"deep": [1, 2]}}}"""
    val text = version1(logs = logs, settings = """{"extra": 1}""").dropLast(1) + """, "x": []}"""

    val read = readOk(text)

    assertEquals(1, read.data.history.logs.size)
    assertEquals(emptyList<BackupNote>(), read.notes)
  }

  @Test
  fun aNoteOverTheLongestIsShortenedAndCounted() {
    val longest = "a".repeat(10_000)
    val logs =
        """{"2025-03-01": {"note": "${longest}b"}, "2025-03-02": {"note": "$longest"},
            "2025-03-03": {"note": "${longest.repeat(3)}"}}"""
    val days =
        """[{"date": "2025-03-01", "note": "${longest}b"}, {"date": "2025-03-02", "note": "$longest"},
            {"date": "2025-03-03", "note": "${longest.repeat(3)}"}]"""

    for (text in listOf(version1(logs = logs), version2(days = days))) {
      val read = readOk(text)

      assertEquals(List(3) { longest }, read.data.history.logs.values.map { it.note })
      assertEquals(listOf(note(BackupNote.Kind.LONG_NOTE, 2)), read.notes)
    }
  }

  @Test
  fun aByteOrderMarkInFrontIsLeftOut() {
    assertEquals(SAMPLE_HISTORY, readOk("\uFEFF" + webSample()).data.history)
  }

  private companion object {
    fun week(start: String, end: String?) = SharkWeek(day(start), end?.let(::day))

    fun log(
        date: String,
        flow: FlowLevel?,
        symptoms: List<String> = emptyList(),
        note: String = "",
    ) = day(date) to DayLog(day(date), flow, symptoms, note)

    val SAMPLE_HISTORY =
        History(
            sharkWeeks =
                listOf(
                    week("2025-02-01", "2025-02-06"),
                    week("2025-03-03", "2025-03-08"),
                    week("2025-03-30", "2025-04-03"),
                    week("2025-04-28", null),
                ),
            logs =
                mapOf(
                    log("2025-03-28", null, listOf("cramps", "low mood")),
                    log("2025-03-29", null, note = "said \"not today\"; stayed in 🌊"),
                    log(
                        "2025-03-30",
                        FlowLevel.MEDIUM,
                        listOf("cramps"),
                        "first line\nsecond line",
                    ),
                    log("2025-03-31", FlowLevel.HEAVY),
                    log("2025-04-01", FlowLevel.LIGHT, listOf("tiredness", "headache")),
                    log("2025-04-02", FlowLevel.SPOTTING),
                    log("2025-04-03", FlowLevel.NONE, listOf("bloating")),
                ),
            notStart = setOf(day("2025-02-14"), day("2025-02-15")),
        )

    val SAMPLE_SETTINGS =
        Settings(
            headsUpDays = 5,
            remindersOn = true,
            lastNotified = day("2025-04-28"),
            checkin = CheckinMode.MORE,
            gear = listOf("binder", "tape"),
            customGear = listOf("heat pack"),
            customSymptoms = listOf("nausea"),
            tipsModel = "claude-haiku-5-5",
            includeNotes = true,
            tipsOnOpen = true,
            theme = ThemeName.OCEAN,
            tide = false,
        )
  }
}

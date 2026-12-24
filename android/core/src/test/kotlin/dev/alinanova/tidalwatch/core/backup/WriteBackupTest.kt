package dev.alinanova.tidalwatch.core.backup

import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SANE_MODEL_IDS
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.model.ThemeName
import java.time.LocalDate
import kotlin.random.Random
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private const val SEED = 6725
private const val GENERATED = 300

/** Texts that a careless writer or reader would spoil. */
private val WORDS =
    listOf(
        "cramps",
        "low mood",
        "🌊 calm 🦈",
        "said \"not today\"",
        "back\\slash",
        "two\nlines\tand a tab",
        "{[not nesting",
        "null",
        "true",
        "2025-03-01",
        "control \u0001",
        "é ü 中",
    )

class WriteBackupTest {
  /** As one stored before there was a longest note: the file must load without a word. */
  @Test
  fun aLongerNoteIsWrittenAsItWouldBeKept() {
    val date = LocalDate.of(2025, 3, 1)
    val log = DayLog(date, null, emptyList(), "a".repeat(10_001))
    val data = BackupData(History(logs = mapOf(date to log)), Settings())

    val read = readOk(writeBackup(data, date))

    assertEquals(emptyList<BackupNote>(), read.notes)
    assertEquals(10_000, read.data.history.logs.getValue(date).note.length)
  }

  private val savedOn = day("2025-05-01")

  @Test
  fun whatIsWrittenReadsBackTheSame() {
    val random = Random(SEED)
    repeat(GENERATED) {
      val data = random.backup()

      val read = readOk(writeBackup(data, savedOn))

      assertEquals(data, read.data)
      assertEquals(emptyList<BackupNote>(), read.notes)
    }
  }

  @Test
  fun nothingAtAllReadsBackTheSame() {
    val data = BackupData(History(), Settings())

    assertEquals(data, readOk(writeBackup(data, savedOn)).data)
  }

  @Test
  fun theSameDataGivesTheSameTextWhateverOrderItCameIn() {
    val data = Random(SEED).backup()
    val history = data.history
    val turned =
        History(
            history.sharkWeeks.reversed(),
            history.logs.entries.reversed().associate { it.key to it.value },
            history.notStart.reversed().toSet(),
        )

    assertEquals(
        writeBackup(data, savedOn),
        writeBackup(BackupData(turned, data.settings), savedOn),
    )
  }

  @Test
  fun theFileHasTheVersion2Shape() {
    val history =
        History(
            listOf(SharkWeek(day("2025-04-01"), null)),
            listOf("2025-04-03", "2025-04-02").associate {
              day(it) to DayLog(day(it), null, listOf("cramps"), "")
            },
        )

    val text = writeBackup(BackupData(history, Settings()), savedOn)

    assertTrue('\n' in text, "pretty-printed")
    val root = Json.parseToJsonElement(text).jsonObject
    assertEquals(
        listOf("format", "version", "savedOn", "sharkWeeks", "days", "notStart", "settings"),
        root.keys.toList(),
    )
    val days = root.getValue("days").jsonArray.map { it.jsonObject }
    assertEquals(listOf("date", "flow", "symptoms", "note"), days.first().keys.toList())
    assertEquals(
        listOf("\"2025-04-02\"", "\"2025-04-03\""),
        days.map { it.getValue("date").toString() },
    )
    assertEquals(
        setOf(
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
        ),
        root.getValue("settings").jsonObject.keys,
    )
  }

  @Test
  fun theFileIsNamedAsTheWebAppNamesIt() {
    assertEquals("tidal-watch-backup-2025-05-01.json", backupFileName(savedOn))
  }

  private fun Random.date(): LocalDate = day("2024-01-01").plusDays(nextLong(800))

  private fun Random.maybeDate(): LocalDate? = if (nextBoolean()) date() else null

  private fun Random.words(): List<String> = List(nextInt(4)) { WORDS.random(this) }

  private fun Random.log(date: LocalDate): DayLog {
    val flow = (FlowLevel.entries + null).random(this)
    val note = if (nextBoolean()) WORDS.random(this) else ""
    // A day with nothing in it is never stored, so a symptom stands in for nothing. Nor is a
    // symptom stored twice for one day.
    val symptoms =
        words().distinct().ifEmpty {
          if (flow == null && note == "") listOf("nausea") else emptyList()
        }
    return DayLog(date, flow, symptoms, note)
  }

  private fun Random.backup(): BackupData {
    val history =
        History(
            List(nextInt(6)) { SharkWeek(date(), maybeDate()) },
            List(nextInt(8)) { date() }.associateWith { log(it) },
            List(nextInt(3)) { date() }.toSet(),
        )
    val settings =
        Settings(
            headsUpDays = nextInt(1, 8),
            remindersOn = nextBoolean(),
            lastNotified = maybeDate(),
            checkin = CheckinMode.entries.random(this),
            lastCheckin = maybeDate(),
            gear = words(),
            customGear = words(),
            customSymptoms = words(),
            tipsModel = SANE_MODEL_IDS.random(this),
            includeNotes = nextBoolean(),
            tipsOnOpen = nextBoolean(),
            theme = ThemeName.entries.random(this),
            tide = nextBoolean(),
        )
    return BackupData(history, settings)
  }
}

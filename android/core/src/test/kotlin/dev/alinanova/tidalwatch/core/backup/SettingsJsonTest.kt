package dev.alinanova.tidalwatch.core.backup

import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SANE_MODEL_IDS
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.ThemeName
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

/** Every setting away from its default. */
private val EVERY =
    Settings(
        headsUpDays = 6,
        remindersOn = true,
        lastNotified = day("2026-03-01"),
        checkin = CheckinMode.MORE,
        lastCheckin = day("2026-02-28"),
        gear = listOf("tape", "binder"),
        customGear = listOf("a \"thing\"\nof two lines 🌊 [{"),
        customSymptoms = listOf("tired", "achy"),
        tipsModel = "claude-haiku-5-5",
        includeNotes = true,
        tipsOnOpen = true,
        theme = ThemeName.KELP,
        tide = false,
    )

class SettingsJsonTest {
  @Test
  fun everySettingComesBack() {
    assertEquals(EVERY, settingsFromJson(settingsToJson(EVERY)))
    assertEquals(Settings(), settingsFromJson(settingsToJson(Settings())))
  }

  @Test
  fun anySaneModelIdComesBack() {
    for (model in SANE_MODEL_IDS) {
      val settings = Settings(tipsModel = model)
      assertEquals(settings, settingsFromJson(settingsToJson(settings)), model)
    }
  }

  @Test
  fun itIsTheSettingsObjectOfABackup() {
    val backup = writeBackup(BackupData(History(), EVERY), day("2026-03-01"))

    assertEquals(
        Json.parseToJsonElement(backup).jsonObject["settings"],
        Json.parseToJsonElement(settingsToJson(EVERY)),
    )
  }

  @Test
  fun whatCannotBeReadGivesTheDefaults() {
    val whole = settingsToJson(EVERY)
    val deep = "[".repeat(100_000)
    val zeroes = Char(0).toString().repeat(64)
    val damaged =
        listOf(
            "",
            " ",
            "not json",
            zeroes,
            "[]",
            "[$whole]",
            "5",
            "null",
            deep,
            "{\"gear\": $deep",
        ) + whole.indices.map { whole.take(it) }

    for (text in damaged) {
      assertEquals(Settings(), settingsFromJson(text), text.take(200))
    }
  }

  @Test
  fun oneWrongSettingIsTheDefaultAndTheOthersStay() {
    val wrong = settingsToJson(EVERY).replace("\"kelp\"", "\"neon\"")

    assertNotEquals(settingsToJson(EVERY), wrong)
    assertEquals(EVERY.copy(theme = ThemeName.CLASSIC), settingsFromJson(wrong))
  }
}

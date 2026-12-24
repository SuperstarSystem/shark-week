package dev.alinanova.tidalwatch.core.backup

import dev.alinanova.tidalwatch.core.model.BAD_MODEL_IDS
import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.SANE_MODEL_IDS
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.model.WEB_APP_MODELS
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ReadBackupSettingsTest {
  @Test
  fun missingAndNullSettingsAreTheDefaultsWithoutANote() {
    val nulls =
        """{"headsUp": null, "notify": null, "lastNotified": null, "checkin": null,
            "lastCheckin": "", "gear": null, "customGear": null, "customSymptoms": null,
            "model": null, "includeNotes": null, "autoTips": null, "theme": null, "tide": null}"""

    for (text in
        listOf("""{"starts": []}""", version1(settings = "null"), version1(settings = nulls))) {
      val read = readOk(text)
      assertEquals(Settings(), read.data.settings, text)
      assertEquals(emptyList<BackupNote>(), read.notes, text)
    }
  }

  @Test
  fun settingsThatAreNotAnObjectAreOneBadSetting() {
    for (settings in listOf("[]", "5", """"ocean"""")) {
      val read = readOk(version1(settings = settings))
      assertEquals(Settings(), read.data.settings, settings)
      assertEquals(listOf(note(BackupNote.Kind.BAD_SETTING)), read.notes, settings)
    }
  }

  @Test
  fun eachSettingOfTheWrongTypeIsTheDefaultAndNoted() {
    val wrong =
        mapOf(
            "headsUp" to listOf(""""3"""", "true", "2.5", "[]", "three", "3d", "NaN"),
            "notify" to listOf(""""true"""", "1", "TRUE"),
            "lastNotified" to listOf(""""soon"""", "20250301", """"2025-02-31"""", "false"),
            "checkin" to listOf(""""often"""", "0", """"OFF""""),
            "lastCheckin" to listOf(""""2025-13-01"""", "{}"),
            "gear" to listOf(""""binder"""", "{}", "1"),
            "customGear" to listOf("true"),
            "customSymptoms" to listOf("""{"a": 1}"""),
            "model" to listOf(""""Claude Unknown"""", "1", "[]", "true", "{}"),
            "includeNotes" to listOf(""""yes"""", "0"),
            "autoTips" to listOf("[true]"),
            "theme" to listOf(""""neon"""", "7"),
            "tide" to listOf(""""false""""),
        )
    for ((name, values) in wrong) {
      for (value in values) {
        val read = readOk(version1(settings = """{"$name": $value}"""))
        assertEquals(Settings(), read.data.settings, "$name $value")
        assertEquals(listOf(note(BackupNote.Kind.BAD_SETTING)), read.notes, "$name $value")
      }
    }
  }

  @Test
  fun badSettingsAreCountedAndTheOthersAreKept() {
    val settings =
        """{"theme": "neon", "model": "claude-sonnet-5-5", "checkin": "often", "notify": true}"""

    val read = readOk(version1(settings = settings))

    assertEquals(Settings(remindersOn = true, tipsModel = "claude-sonnet-5-5"), read.data.settings)
    assertEquals(listOf(note(BackupNote.Kind.BAD_SETTING, 2)), read.notes)
  }

  @Test
  fun whatIsNotATextIsDroppedFromAListAndTheListIsNoted() {
    val read = readOk(version1(settings = """{"gear": ["binder", 1, null, "tape"]}"""))

    assertEquals(listOf("binder", "tape"), read.data.settings.gear)
    assertEquals(listOf(note(BackupNote.Kind.BAD_SETTING)), read.notes)
  }

  @Test
  fun headsUpDaysOutOfRangeArePulledIntoRangeAndNoted() {
    val cases =
        mapOf(
            "0" to 1,
            "-4" to 1,
            "8" to 7,
            "99999999999999999999" to 7,
            "1e999999" to 7,
            "-1e999999" to 1,
        )
    for ((value, days) in cases) {
      val read = readOk(version1(settings = """{"headsUp": $value}"""))
      assertEquals(days, read.data.settings.headsUpDays, value)
      assertEquals(listOf(note(BackupNote.Kind.BAD_SETTING)), read.notes, value)
    }
  }

  @Test
  fun headsUpDaysInRangeAreKept() {
    for (days in 1..7) {
      val read = readOk(version1(settings = """{"headsUp": $days}"""))
      assertEquals(days, read.data.settings.headsUpDays)
      assertEquals(emptyList<BackupNote>(), read.notes)
    }
  }

  @Test
  fun everyWordOfTheChoicesIsKnown() {
    for (theme in ThemeName.entries) {
      val read = readOk(version2(settings = """{"theme": "${theme.key}"}"""))
      assertEquals(theme, read.data.settings.theme)
    }
    for (mode in CheckinMode.entries) {
      val read = readOk(version2(settings = """{"checkin": "${mode.key}"}"""))
      assertEquals(mode, read.data.settings.checkin)
    }
  }

  @Test
  fun anySaneModelIdIsTakenAsItIs() {
    for (model in SANE_MODEL_IDS) {
      val read = readOk(version2(settings = """{"model": "$model"}"""))
      assertEquals(model, read.data.settings.tipsModel)
      assertEquals(emptyList<BackupNote>(), read.notes, model)
    }
  }

  @Test
  fun theWebAppsModelsLoadFromItsBackups() {
    for (model in WEB_APP_MODELS) {
      val read = readOk(version1(settings = """{"model": "$model"}"""))
      assertEquals(model, read.data.settings.tipsModel)
      assertEquals(emptyList<BackupNote>(), read.notes, model)
    }
  }

  @Test
  fun aModelIdOfABadShapeIsTheDefaultAndNoted() {
    for (model in BAD_MODEL_IDS) {
      val read = readOk(version2(settings = """{"model": ${JsonPrimitive(model)}}"""))
      assertEquals(Settings(), read.data.settings, model)
      assertEquals(listOf(note(BackupNote.Kind.BAD_SETTING)), read.notes, model)
    }
  }
}

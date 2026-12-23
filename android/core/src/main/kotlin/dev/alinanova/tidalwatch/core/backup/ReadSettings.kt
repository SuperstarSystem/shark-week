package dev.alinanova.tidalwatch.core.backup

import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.ThemeName
import dev.alinanova.tidalwatch.core.model.TipsModel
import java.time.LocalDate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/**
 * The settings in [values]. Only these names are read, so an API key or a lock in the file goes
 * nowhere. A setting that is missing or null gets its default; one that is there and wrong gets its
 * default too, and is noted. This is stricter than the web app's `normalise`.
 */
internal fun readSettings(values: JsonObject, notes: Notes): Settings {
  val read = SettingReader(values, notes)
  val defaults = Settings()
  val settings =
      Settings(
          remindersOn = read.value(Keys.NOTIFY, defaults.remindersOn) { it.booleanOrNull() },
          lastNotified = read.date(Keys.LAST_NOTIFIED),
          checkin =
              read.value(Keys.CHECKIN, defaults.checkin) { value ->
                value.textOrNull()?.let(CheckinMode::fromKey)
              },
          lastCheckin = read.date(Keys.LAST_CHECKIN),
          gear = read.texts(Keys.GEAR),
          customGear = read.texts(Keys.CUSTOM_GEAR),
          customSymptoms = read.texts(Keys.CUSTOM_SYMPTOMS),
          tipsModel =
              read.value(Keys.MODEL, defaults.tipsModel) { value ->
                value.textOrNull()?.let(TipsModel::fromKey)
              },
          includeNotes =
              read.value(Keys.INCLUDE_NOTES, defaults.includeNotes) { it.booleanOrNull() },
          tipsOnOpen = read.value(Keys.AUTO_TIPS, defaults.tipsOnOpen) { it.booleanOrNull() },
          theme =
              read.value(Keys.THEME, defaults.theme) { value ->
                value.textOrNull()?.let(ThemeName::fromKey)
              },
          tide = read.value(Keys.TIDE, defaults.tide) { it.booleanOrNull() },
      )
  return read.withHeadsUpDays(settings)
}

private class SettingReader(private val values: JsonObject, private val notes: Notes) {
  /** The setting [name] as [convert] reads it; it gives null for a value that is wrong. */
  fun <T> value(name: String, default: T, convert: (JsonElement) -> T?): T {
    val value = values[name]
    if (value == null || value is JsonNull) return default
    return convert(value) ?: default.also { noteBadSetting() }
  }

  /** A date, or none. */
  fun date(name: String): LocalDate? {
    val value = values[name]
    val date = dateOrNull(value.textOrNull())
    if (date == null && !value.isBlankValue()) noteBadSetting()
    return date
  }

  /** A list of texts. What is in it and is not a text is dropped, and the setting noted. */
  fun texts(name: String): List<String> =
      value(name, emptyList()) { value ->
        (value as? JsonArray)?.let { list ->
          val texts = list.mapNotNull { it.textOrNull() }
          if (texts.size < list.size) noteBadSetting()
          texts
        }
      }

  /** [settings] with the file's heads-up days, pulled into range and noted if they were not. */
  fun withHeadsUpDays(settings: Settings): Settings {
    val days = value(Keys.HEADS_UP, settings.headsUpDays.toDouble()) { it.wholeNumberOrNull() }
    val result = settings.withHeadsUpDays(days.toInt())
    if (result.headsUpDays.toDouble() != days) noteBadSetting()
    return result
  }

  private fun noteBadSetting() = notes.add(BackupNote.Kind.BAD_SETTING)
}

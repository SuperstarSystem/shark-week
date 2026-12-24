package dev.alinanova.tidalwatch.core.backup

import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.cutNote
import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

private val PRETTY = Json { prettyPrint = true }

/** [data] as a version 2 backup file. The same input gives the same text. */
fun writeBackup(data: BackupData, savedOn: LocalDate): String {
  val root = buildJsonObject {
    put(Keys.FORMAT_MARK, FORMAT)
    put(Keys.VERSION_NUMBER, VERSION)
    put(Keys.SAVED_ON, savedOn.toString())
    putHistory(data.history)
    put(Keys.SETTINGS, settingsJson(data.settings))
  }
  return PRETTY.encodeToString(JsonElement.serializer(), root)
}

private fun JsonObjectBuilder.putHistory(history: History) {
  putJsonArray(Keys.SHARK_WEEKS) {
    history.sharkWeeks.forEach { week ->
      addJsonObject {
        put(Keys.START, week.start.toString())
        put(Keys.END, week.end?.toString())
      }
    }
  }
  putJsonArray(Keys.DAYS) {
    history.logs.values
        .sortedBy { it.date }
        .forEach { log ->
          addJsonObject {
            put(Keys.DATE, log.date.toString())
            put(Keys.FLOW, log.flow?.key)
            put(Keys.SYMPTOMS, texts(log.symptoms))
            // Also one stored before there was a longest note, so that the file loads without a
            // word.
            put(Keys.NOTE, cutNote(log.note))
          }
        }
  }
  putJsonArray(Keys.NOT_START) { history.notStart.sorted().forEach { add(it.toString()) } }
}

internal fun settingsJson(settings: Settings): JsonObject = buildJsonObject {
  put(Keys.HEADS_UP, settings.headsUpDays)
  put(Keys.NOTIFY, settings.remindersOn)
  put(Keys.LAST_NOTIFIED, settings.lastNotified?.toString())
  put(Keys.CHECKIN, settings.checkin.key)
  put(Keys.LAST_CHECKIN, settings.lastCheckin?.toString())
  put(Keys.GEAR, texts(settings.gear))
  put(Keys.CUSTOM_GEAR, texts(settings.customGear))
  put(Keys.CUSTOM_SYMPTOMS, texts(settings.customSymptoms))
  put(Keys.MODEL, settings.tipsModel)
  put(Keys.INCLUDE_NOTES, settings.includeNotes)
  put(Keys.AUTO_TIPS, settings.tipsOnOpen)
  put(Keys.THEME, settings.theme.key)
  put(Keys.TIDE, settings.tide)
}

private fun texts(values: List<String>): JsonArray = JsonArray(values.map(::JsonPrimitive))

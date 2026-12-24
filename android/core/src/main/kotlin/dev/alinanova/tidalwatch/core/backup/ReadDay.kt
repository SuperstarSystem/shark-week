package dev.alinanova.tidalwatch.core.backup

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.MAX_NOTE_LENGTH
import dev.alinanova.tidalwatch.core.model.asKept
import java.time.LocalDate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

// What was logged for one day, as both shapes of a backup write it.

/**
 * The log of one day, or null if nothing is left of it: such a day is not kept. What could not be
 * read of a day is noted; of a day that is gone for that, only that it is.
 */
internal fun readDay(date: LocalDate, day: JsonObject, notes: Notes): DayLog? {
  val damage = mutableListOf<BackupNote.Kind>()
  val flow = readFlow(day[Keys.FLOW], damage)
  val symptoms = readSymptoms(day[Keys.SYMPTOMS], damage)
  val note = readNote(day[Keys.NOTE], damage)
  val log = DayLog(date, flow, symptoms, note).asKept()
  if (log == null && damage.isNotEmpty()) {
    notes.add(BackupNote.Kind.BAD_DAY)
  } else {
    damage.forEach(notes::add)
  }
  return log
}

private fun readFlow(value: JsonElement?, damage: MutableList<BackupNote.Kind>): FlowLevel? {
  val flow = value.textOrNull()?.let(FlowLevel::fromKey)
  if (flow == null && !value.isBlankValue()) damage.add(BackupNote.Kind.UNKNOWN_FLOW)
  return flow
}

private fun readSymptoms(
    value: JsonElement?,
    damage: MutableList<BackupNote.Kind>,
): List<String> {
  val list = value as? JsonArray
  val texts = list.orEmpty().mapNotNull { it.textOrNull() }
  val whole = if (list == null) value.isBlankValue() else texts.size == list.size
  if (!whole) damage.add(BackupNote.Kind.BAD_SYMPTOMS)
  return texts
}

private fun readNote(value: JsonElement?, damage: MutableList<BackupNote.Kind>): String {
  val note = value.textOrNull()
  if (note == null && !value.isBlankValue()) damage.add(BackupNote.Kind.BAD_NOTE)
  if (note != null && note.length > MAX_NOTE_LENGTH) damage.add(BackupNote.Kind.LONG_NOTE)
  return note.orEmpty()
}

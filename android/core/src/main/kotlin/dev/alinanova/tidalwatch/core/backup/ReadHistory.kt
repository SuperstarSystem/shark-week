package dev.alinanova.tidalwatch.core.backup

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.MAX_NOTE_LENGTH
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.model.asKept
import java.time.LocalDate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/** The web app's shape: starts, and ends and logs kept by date. */
internal fun readHistory1(
    starts: JsonArray,
    ends: JsonElement?,
    logs: JsonElement?,
    notStart: JsonElement?,
    notes: Notes,
): History {
  val dates = starts.mapNotNull { start ->
    dateOrNull(start.textOrNull()).also { if (it == null) notes.add(BackupNote.Kind.BAD_START) }
  }
  val endsByStart = readEnds(notes.objectIn(ends, BackupNote.Kind.BAD_END), dates.toSet(), notes)
  return History(
      sharkWeeks = dates.map { SharkWeek(it, endsByStart[it]) },
      logs = readLogs(notes.objectIn(logs, BackupNote.Kind.BAD_DAY), notes),
      notStart = readNotStart(notStart, notes),
  )
}

/**
 * This app's shape: a list of shark weeks and a list of days. A date listed twice counts once, the
 * last entry; the date is noted if the entries differ, as then something is left out.
 */
internal fun readHistory2(
    weeks: JsonArray,
    days: JsonArray,
    notStart: JsonElement?,
    notes: Notes,
): History {
  val sharkWeeks = weeks.mapNotNull { readSharkWeek(it, notes) }
  noteDoubles(sharkWeeks, SharkWeek::start, BackupNote.Kind.DOUBLE_START, notes)
  val logs = days.mapNotNull { readListedDay(it, notes) }
  noteDoubles(logs, DayLog::date, BackupNote.Kind.DOUBLE_DAY, notes)
  return History(
      sharkWeeks = sharkWeeks,
      logs = logs.associateBy { it.date },
      notStart = readNotStart(notStart, notes),
  )
}

/** Notes, once each, the dates under which [entries] that are not the same are listed. */
private fun <T> noteDoubles(
    entries: List<T>,
    dateOf: (T) -> LocalDate,
    kind: BackupNote.Kind,
    notes: Notes,
) {
  val doubled = entries.groupBy(dateOf).values.count { it.distinct().size > 1 }
  repeat(doubled) { notes.add(kind) }
}

private fun readEnds(
    ends: JsonObject,
    starts: Set<LocalDate>,
    notes: Notes,
): Map<LocalDate, LocalDate> = buildMap {
  for ((key, value) in ends) {
    if (value.isBlankValue()) continue
    val start = dateOrNull(key)?.takeIf { it in starts }
    val end = dateOrNull(value.textOrNull())
    if (start == null || end == null) notes.add(BackupNote.Kind.BAD_END) else put(start, end)
  }
}

private fun readLogs(logs: JsonObject, notes: Notes): Map<LocalDate, DayLog> = buildMap {
  for ((key, value) in logs) {
    val date = dateOrNull(key)
    if (date == null || value !is JsonObject) {
      notes.add(BackupNote.Kind.BAD_DAY)
    } else {
      readDay(date, value, notes)?.let { put(date, it) }
    }
  }
}

private fun readSharkWeek(item: JsonElement, notes: Notes): SharkWeek? {
  val week = item as? JsonObject
  val start = dateOrNull(week?.get(Keys.START).textOrNull())
  if (week == null || start == null) {
    notes.add(BackupNote.Kind.BAD_START)
    return null
  }
  val value = week[Keys.END]
  val end = dateOrNull(value.textOrNull())
  if (end == null && !value.isBlankValue()) notes.add(BackupNote.Kind.BAD_END)
  return SharkWeek(start, end)
}

private fun readListedDay(item: JsonElement, notes: Notes): DayLog? {
  val day = item as? JsonObject
  val date = dateOrNull(day?.get(Keys.DATE).textOrNull())
  if (day == null || date == null) {
    notes.add(BackupNote.Kind.BAD_DAY)
    return null
  }
  return readDay(date, day, notes)
}

/**
 * The log of one day, or null if nothing is left of it: such a day is not kept. What could not be
 * read of a day is noted; of a day that is gone for that, only that it is.
 */
private fun readDay(date: LocalDate, day: JsonObject, notes: Notes): DayLog? {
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

/** Bad dates in the list are dropped and noted. Something other than a list is a bad setting. */
private fun readNotStart(value: JsonElement?, notes: Notes): Set<LocalDate> {
  if (value != null && value !is JsonNull && value !is JsonArray) {
    notes.add(BackupNote.Kind.BAD_SETTING)
  }
  return (value as? JsonArray)
      .orEmpty()
      .mapNotNull { item ->
        dateOrNull(item.textOrNull()).also {
          if (it == null) notes.add(BackupNote.Kind.BAD_NOT_START)
        }
      }
      .toSet()
}

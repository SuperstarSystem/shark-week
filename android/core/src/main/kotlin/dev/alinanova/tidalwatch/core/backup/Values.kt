package dev.alinanova.tidalwatch.core.backup

import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlin.math.floor
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// What a value of a file is, if it is what is asked for. The parser takes bare words as values, so
// each of these says exactly what counts.

private val DATE = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")
private val INTEGER = Regex("-?[0-9]+")
private val NUMBER = Regex("-?[0-9]+(\\.[0-9]+)?([eE][+-]?[0-9]+)?")

internal fun JsonElement?.textOrNull(): String? =
    (this as? JsonPrimitive)?.takeIf { it.isString }?.content

/** The text of a value written without quotes: a number, true, false or null. */
private fun JsonElement?.bareOrNull(): String? =
    (this as? JsonPrimitive)?.takeUnless { it.isString }?.content

internal fun JsonElement?.booleanOrNull(): Boolean? = bareOrNull()?.toBooleanStrictOrNull()

/** A whole number written as one. One too large to hold counts as the largest there is. */
internal fun JsonElement?.integerOrNull(): Int? {
  val digits = bareOrNull()?.takeIf(INTEGER::matches) ?: return null
  return digits.toIntOrNull() ?: if (digits.startsWith('-')) Int.MIN_VALUE else Int.MAX_VALUE
}

/** A number with no fraction. It is infinite if it was too large to hold. */
internal fun JsonElement?.wholeNumberOrNull(): Double? =
    bareOrNull()?.takeIf(NUMBER::matches)?.toDouble()?.takeIf { it == floor(it) }

/** A real calendar date written as YYYY-MM-DD. */
internal fun dateOrNull(text: String?): LocalDate? {
  if (text == null || !DATE.matches(text)) return null
  return try {
    LocalDate.parse(text)
  } catch (_: DateTimeParseException) {
    null
  }
}

/** Whether there is nothing here: no field, null or an empty text. */
internal fun JsonElement?.isBlankValue(): Boolean =
    this == null || this is JsonNull || textOrNull() == ""

/** The count of what was dropped or changed while reading one file. */
internal class Notes {
  private val counts = mutableMapOf<BackupNote.Kind, Int>()

  fun add(kind: BackupNote.Kind) {
    counts[kind] = (counts[kind] ?: 0) + 1
  }

  /** The object in [value]. Anything else reads as an empty one, noted if something was there. */
  fun objectIn(value: JsonElement?, kind: BackupNote.Kind): JsonObject {
    if (value != null && value !is JsonNull && value !is JsonObject) add(kind)
    return value as? JsonObject ?: JsonObject(emptyMap())
  }

  fun toList(): List<BackupNote> =
      BackupNote.Kind.entries.mapNotNull { kind -> counts[kind]?.let { BackupNote(kind, it) } }
}

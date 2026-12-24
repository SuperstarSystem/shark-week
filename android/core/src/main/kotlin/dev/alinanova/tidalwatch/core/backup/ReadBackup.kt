package dev.alinanova.tidalwatch.core.backup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/**
 * How deep a file may nest. A backup needs 4; the parser recurses, so a file made to nest far
 * deeper would run it out of stack.
 */
private const val MAX_DEPTH = 64

/** Some editors put this mark in front of a file. The web app's reader drops it too. */
private const val BYTE_ORDER_MARK = "\uFEFF"

/**
 * Reads a backup of the web app (version 1) or of this app (version 2). Loading replaces
 * everything, so what is not clearly a backup is [BackupRead.NotABackup]. Nothing in the file makes
 * this throw, and nothing of the file is put into a message.
 */
fun readBackup(text: String): BackupRead {
  val root = parseObject(text.removePrefix(BYTE_ORDER_MARK)) ?: return BackupRead.NotABackup
  return if (Keys.FORMAT_MARK in root) readMarked(root) else readUnmarked(root)
}

internal fun parseObject(text: String): JsonObject? {
  if (nestsDeeperThan(text, MAX_DEPTH)) return null
  return try {
    Json.parseToJsonElement(text) as? JsonObject
  } catch (_: IllegalArgumentException) {
    // The parser's message quotes the file, so it goes no further.
    null
  }
}

/** Whether brackets outside strings are ever open more than [limit] deep. */
private fun nestsDeeperThan(text: String, limit: Int): Boolean {
  var depth = 0
  var inString = false
  var escaped = false
  for (char in text) {
    if (inString) {
      inString = escaped || char != '"'
      escaped = !escaped && char == '\\'
    } else {
      when (char) {
        '"' -> inString = true
        '{',
        '[' -> depth++
        '}',
        ']' -> depth--
      }
      if (depth > limit) return true
    }
  }
  return false
}

/** A file with a mark: this app's version 2, or newer than that. */
private fun readMarked(root: JsonObject): BackupRead {
  val version = root[Keys.VERSION_NUMBER].integerOrNull()
  return when {
    root[Keys.FORMAT_MARK].textOrNull() != FORMAT || version == null -> BackupRead.NotABackup
    version > VERSION -> BackupRead.TooNew(version)
    version == VERSION -> readVersion2(root)
    else -> BackupRead.NotABackup
  }
}

private fun readVersion2(root: JsonObject): BackupRead {
  val weeks = root[Keys.SHARK_WEEKS] as? JsonArray
  val days = root[Keys.DAYS] as? JsonArray
  if (weeks == null || days == null) return BackupRead.NotABackup
  val notes = Notes()
  val settings = notes.objectIn(root[Keys.SETTINGS], BackupNote.Kind.BAD_SETTING)
  val history = readHistory2(weeks, days, root[Keys.NOT_START], notes)
  // Only said to the user, so one that is not a date is left out and nothing is noted.
  val savedOn = dateOrNull(root[Keys.SAVED_ON].textOrNull())
  val data = BackupData(history, readSettings(settings, notes))
  return BackupRead.Ok(data, notes.toList(), savedOn)
}

/** A file with no mark is the web app's if it has a list of starts. */
private fun readUnmarked(root: JsonObject): BackupRead {
  val starts = root[Keys.STARTS] as? JsonArray ?: return BackupRead.NotABackup
  val notes = Notes()
  val settings = notes.objectIn(root[Keys.SETTINGS], BackupNote.Kind.BAD_SETTING)
  val history =
      readHistory1(starts, root[Keys.ENDS], root[Keys.LOGS], settings[Keys.NOT_START], notes)
  return BackupRead.Ok(BackupData(history, readSettings(settings, notes)), notes.toList())
}

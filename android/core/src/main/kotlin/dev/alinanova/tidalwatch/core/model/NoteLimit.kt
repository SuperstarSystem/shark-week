package dev.alinanova.tidalwatch.core.model

// Android cannot read back a database row of about 2 MB, so a note has a longest length.

/** The longest note the app keeps, counted as [String.length] counts: in UTF-16 units. */
const val MAX_NOTE_LENGTH: Int = 10_000

/** What a reader sees as one character, such as a flag or a family emoji. */
private val CHARACTER = Regex("\\X")

/**
 * The last place, at [at] or before it, where [text] may be cut without cutting into a character. A
 * character that begins the text and is longer than [at] is cut all the same, though never between
 * the two units of one code point.
 */
fun cutPoint(text: CharSequence, at: Int): Int {
  if (at >= text.length) return text.length
  val whole = CHARACTER.findAll(text).map { it.range.last + 1 }.takeWhile { it <= at }.lastOrNull()
  return whole ?: if (at > 0 && text[at - 1].isHighSurrogate()) at - 1 else at
}

/** [note] as it is kept: no longer than [MAX_NOTE_LENGTH], its end cut off if need be. */
fun cutNote(note: String): String =
    if (note.length <= MAX_NOTE_LENGTH) note else note.substring(0, cutPoint(note, MAX_NOTE_LENGTH))

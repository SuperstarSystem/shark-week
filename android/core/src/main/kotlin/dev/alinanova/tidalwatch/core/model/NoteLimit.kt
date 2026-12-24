package dev.alinanova.tidalwatch.core.model

import java.util.regex.Pattern

// Android cannot read back a database row of about 2 MB, so a note has a longest length.

/** The longest note the app keeps, counted as [String.length] counts: in UTF-16 units. */
const val MAX_NOTE_LENGTH: Int = 10_000

/** What a reader sees as one character, such as a flag or a family emoji. */
private val CHARACTER = Pattern.compile("\\X")

/**
 * The last place, at [at] or before it, where [text] may be cut without cutting into a character. A
 * character that begins the text and is longer than [at] is cut all the same, though never between
 * the two units of one code point.
 */
fun cutPoint(text: CharSequence, at: Int): Int {
  if (at <= 0 || at >= text.length) return at.coerceIn(0, text.length)
  // Whether a character ends somewhere hangs on what is before and on the one code point after, so
  // what follows [at] by more need not be read. And one matcher: on Android each new one copies its
  // whole text.
  val window = text.subSequence(0, minOf(text.length, at + 2)).toString()
  val characters = CHARACTER.matcher(window)
  var whole = 0
  while (characters.find() && characters.end() <= at) whole = characters.end()
  return when {
    whole > 0 -> whole
    window[at - 1].isHighSurrogate() -> at - 1
    else -> at
  }
}

/** [note] as it is kept: no longer than [MAX_NOTE_LENGTH], its end cut off if need be. */
fun cutNote(note: String): String =
    if (note.length <= MAX_NOTE_LENGTH) note else note.substring(0, cutPoint(note, MAX_NOTE_LENGTH))

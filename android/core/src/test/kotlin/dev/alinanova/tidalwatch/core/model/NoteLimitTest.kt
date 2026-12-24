package dev.alinanova.tidalwatch.core.model

import java.time.LocalDate
import java.util.regex.Pattern
import kotlin.random.Random
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private val DAY: LocalDate = LocalDate.of(2025, 3, 1)

/** A family of four: seven code points joined, eleven UTF-16 units. */
private const val FAMILY = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67\u200D\uD83D\uDC66"

/** A flag: two regional indicators, four UTF-16 units. */
private const val FLAG = "\uD83C\uDDF3\uD83C\uDDF4"

/** The longest note the app keeps, and where a longer one is cut. */
class NoteLimitTest {
  private fun kept(note: String) = checkNotNull(DayLog(DAY, null, emptyList(), note).asKept()).note

  private fun filled(length: Int) = "a".repeat(length)

  /** A text that counts how often it is read, and how much of it is taken out. */
  private class Counted(private val text: String) : CharSequence {
    var reads = 0
      private set

    var taken = 0
      private set

    override val length: Int
      get() {
        reads++
        return text.length
      }

    override fun get(index: Int): Char {
      reads++
      return text[index]
    }

    override fun subSequence(startIndex: Int, endIndex: Int): CharSequence {
      reads++
      taken += endIndex - startIndex
      return text.substring(startIndex, endIndex)
    }

    override fun toString(): String {
      reads++
      taken += text.length
      return text
    }
  }

  /** The cut as the whole text gives it, read once from its start. */
  private fun cutOfTheWhole(text: String, at: Int): Int {
    if (at <= 0 || at >= text.length) return at.coerceIn(0, text.length)
    val characters = Pattern.compile("\\X").matcher(text)
    var cut = 0
    while (characters.find() && characters.end() <= at) cut = characters.end()
    return when {
      cut > 0 -> cut
      text[at - 1].isHighSurrogate() -> at - 1
      else -> at
    }
  }

  // On Android each new matcher copies its whole text, so a cut must not make one per character.
  @Test
  fun aCutReadsAFewTimesAndTakesOnlyWhatIsNeeded() {
    val text = Counted(filled(200_000))

    assertEquals(10_000, cutPoint(text, 10_000))

    assertTrue(text.reads < 10, "reads: ${text.reads}")
    assertEquals(10_002, text.taken)
  }

  @Test
  fun aPlaceBeforeTheTextCutsAtItsStart() {
    assertEquals(0, cutPoint("tea", 0))
    assertEquals(0, cutPoint("tea", -5))
  }

  @Test
  fun aCutIsTheSameAsOneThatReadsTheWholeText() {
    // Halves of joined emoji and flags, and what joins them: the dice put them together.
    val pieces =
        listOf("a", " ", "\r", "\n", "\u0301", "\u200D", "\uFE0F", "\u20E3", "\u2764") +
            listOf("\uD83D\uDC68", "\uD83D\uDC69", "\uD83C\uDFFD", "\uD83C\uDDF3") +
            listOf("\u1100", "\u1161", "\u11A8", "\uAC00", "\u0915", "\u094D", "\u093E", "\u0600") +
            listOf("\uD83C\uDDF4", "\uD83D", "\uDC68", FAMILY, FLAG)
    val dice = Random(1)

    repeat(5_000) {
      val text = buildString { repeat(dice.nextInt(1, 16)) { append(pieces.random(dice)) } }
      for (at in -1..text.length + 1) {
        val units = text.map { it.code.toString(16) }
        assertEquals(cutOfTheWhole(text, at), cutPoint(text, at), "$units at $at")
      }
    }
  }

  @Test
  fun aNoteOfTheLongestLengthStaysAsItIs() {
    val note = filled(10_000)

    assertEquals(10_000, MAX_NOTE_LENGTH)
    assertEquals(note, kept(note))
  }

  @Test
  fun aLongerNoteKeepsItsBeginning() {
    assertEquals(filled(10_000), kept(filled(10_000) + "the end"))
  }

  @Test
  fun aCharacterOfTwoUnitsIsNotCutInHalf() {
    assertEquals(filled(9_999), kept(filled(9_999) + "\uD83C\uDF0A"))
  }

  @Test
  fun aJoinedEmojiOrAFlagGoesWhole() {
    for (cluster in listOf(FAMILY, FLAG, "e\u0301")) {
      for (before in 10_000 - cluster.length + 1..<10_000) {
        assertEquals(filled(before), kept(filled(before) + cluster), "$before $cluster")
      }
      val fits = filled(10_000 - cluster.length) + cluster
      assertEquals(fits, kept(fits + "b"), cluster)
    }
  }

  @Test
  fun oneCharacterLongerThanTheWholeNoteIsStillCutToFit() {
    val endless = "e" + "\u0301".repeat(10_100)

    assertEquals(endless.take(10_000), kept(endless))
  }

  @Test
  fun everyDayOfAHistoryIsCut() {
    val log = DayLog(DAY, FlowLevel.LIGHT, emptyList(), filled(10_001))

    val history = History(logs = mapOf(DAY to log)).asKept()

    assertEquals(filled(10_000), history.logs.getValue(DAY).note)
  }
}

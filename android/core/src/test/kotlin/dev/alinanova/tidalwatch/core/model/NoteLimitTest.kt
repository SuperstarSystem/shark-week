package dev.alinanova.tidalwatch.core.model

import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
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

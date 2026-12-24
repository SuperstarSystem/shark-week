package dev.alinanova.tidalwatch.core.lock

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PinEntryTest {
  private fun typed(digits: String) =
      digits.fold(PinEntry()) { entry, digit -> entry.digit(digit.digitToInt()) }

  @Test
  fun keepsTheDigitsInOrderAndCountsThem() {
    val entry = typed("9021")

    assertEquals("9021", entry.read())
    assertEquals(4, entry.size)
  }

  @Test
  fun aChangeLeavesTheEarlierEntryAsItWas() {
    val entry = typed("12")

    entry.digit(3)
    entry.deleted()

    assertEquals("12", entry.read())
  }

  @Test
  fun takesNothingBeyondEightDigits() {
    val entry = typed("1234567890")

    assertEquals("12345678", entry.read())
    assertEquals(PIN_MAX, entry.size)
  }

  @Test
  fun deletesTheLastDigitAndStopsAtNone() {
    assertEquals("1", typed("12").deleted().read())
    assertEquals(0, PinEntry().deleted().size)
  }

  @Test
  fun isLongEnoughFromFourDigits() {
    assertFalse(typed("123").longEnough)
    assertTrue(typed("1234").longEnough)
  }

  @Test
  fun refusesWhatIsNoDigit() {
    assertThrows(IllegalArgumentException::class.java) { PinEntry().digit(10) }
    assertThrows(IllegalArgumentException::class.java) { PinEntry().digit(-1) }
  }

  @Test
  fun showsNoContentAsText() {
    assertEquals("PinEntry", typed("9021").toString())
    assertEquals(PinEntry().toString(), typed("12345678").toString())
  }
}

package dev.alinanova.tidalwatch.core.lock

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class KeyPressTest {
  private fun typed(digits: String) =
      digits.fold(PinEntry()) { entry, digit -> entry.digit(digit.digitToInt()) }

  private fun press(entry: PinEntry, key: PadKey, waiting: Boolean = false, busy: Boolean = false) =
      keyPress(entry, key, waiting, busy)

  private fun KeyPress.digits() = (this as KeyPress.Typed).entry.read()

  @Test
  fun aDigitIsAddedAndDeleteTakesItAway() {
    assertEquals("127", press(typed("12"), LockEvent.Digit(7)).digits())
    assertEquals("1", press(typed("12"), LockEvent.Delete).digits())
  }

  @Test
  fun okUnderFourDigitsSaysSoAndKeepsThem() {
    assertEquals(KeyPress.TooShort, press(typed("123"), LockEvent.Ok))
  }

  @Test
  fun okFromFourDigitsAsksForACheck() {
    val entry = typed("1234")

    assertEquals(KeyPress.Check(entry), press(entry, LockEvent.Ok))
  }

  @Test
  fun nothingIsTakenWhileWaitingOrBusy() {
    val keys = listOf(LockEvent.Digit(1), LockEvent.Delete, LockEvent.Ok)

    for (key in keys) {
      assertEquals(KeyPress.Ignored, press(typed("1234"), key, waiting = true))
      assertEquals(KeyPress.Ignored, press(typed("1234"), key, busy = true))
    }
  }
}

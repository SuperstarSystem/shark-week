package dev.alinanova.tidalwatch.tips

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What an [Attempt] says of whether anything was sent, from each place it can be in. */
class AttemptTest {
  @Test
  fun `given up while connecting, nothing is ever sent`() {
    val attempt = Attempt {}

    repeat(2) { assertEquals(Outcome.NotSent, attempt.giveUp()) }

    assertFalse(attempt.beginSending())
    assertFalse(attempt.isWanted)
    assertEquals(Outcome.NotSent, attempt.failure())
  }

  @Test
  fun `given up once sending has begun, it stays sent`() {
    val attempt = Attempt {}
    assertTrue(attempt.beginSending())

    repeat(2) { assertEquals(Outcome.Broken, attempt.giveUp()) }

    assertFalse(attempt.isWanted)
    assertEquals(Outcome.Broken, attempt.failure())
  }

  @Test
  fun `sending begins once`() {
    val attempt = Attempt {}

    assertTrue(attempt.beginSending())

    assertFalse(attempt.beginSending())
    assertFalse(attempt.giveUpBeforeSending())
    assertEquals(Outcome.Broken, attempt.failure())
  }

  @Test
  fun `given up before sending, a later giving up still says nothing was sent`() {
    val attempt = Attempt {}

    assertTrue(attempt.giveUpBeforeSending())

    assertEquals(Outcome.NotSent, attempt.giveUp())
    assertFalse(attempt.beginSending())
  }

  // Whatever the order in which the two threads get there, what is said matches what was allowed.
  @Test
  fun `giving up while sending begins says what happened`() {
    repeat(2_000) {
      val attempt = Attempt {}
      var may = false
      val sender = Thread { may = attempt.beginSending() }
      sender.start()
      val said = attempt.giveUp()
      sender.join()

      assertEquals(if (may) Outcome.Broken else Outcome.NotSent, said)
    }
  }
}

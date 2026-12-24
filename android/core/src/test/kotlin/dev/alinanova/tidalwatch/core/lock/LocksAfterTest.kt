package dev.alinanova.tidalwatch.core.lock

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LocksAfterTest {
  private val left = Moment(boot = 3, millis = 100_000)

  private fun back(millis: Long) = left.copy(millis = left.millis + millis)

  @Test
  fun aMinuteAwayDoesNotLockAndMoreDoes() {
    assertFalse(locksAfter(left, back(0)))
    assertFalse(locksAfter(left, back(60_000)))
    assertTrue(locksAfter(left, back(60_001)))
    assertTrue(locksAfter(left, back(61_000)))
  }

  @Test
  fun anotherStartOfThePhoneLocks() {
    assertTrue(locksAfter(left, left.copy(boot = 4)))
  }

  @Test
  fun timeGoneBackwardsLocks() {
    assertTrue(locksAfter(left, back(-1)))
  }
}

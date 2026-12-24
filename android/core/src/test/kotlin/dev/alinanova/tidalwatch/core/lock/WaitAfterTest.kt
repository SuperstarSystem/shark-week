package dev.alinanova.tidalwatch.core.lock

import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class WaitAfterTest {
  @Test
  fun doublesFromThirtySecondsUpToFifteenMinutes() {
    val expected = listOf(30, 60, 120, 240, 480, 900).map { it.seconds }

    assertEquals(expected, (1..6).map(::waitAfter))
  }

  @Test
  fun staysAtFifteenMinutesForAnyLargerNumber() {
    for (rounds in listOf(7, 33, 64, 1_000, Int.MAX_VALUE)) {
      assertEquals(15.minutes, waitAfter(rounds), "$rounds rounds")
    }
  }
}

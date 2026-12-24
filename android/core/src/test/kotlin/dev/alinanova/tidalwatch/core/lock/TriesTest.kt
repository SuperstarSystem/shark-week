package dev.alinanova.tidalwatch.core.lock

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class TriesTest {
  private val start = Moment(boot = 3, millis = 100_000)

  private fun after(seconds: Int) = start.copy(millis = start.millis + seconds * 1000L)

  private fun wrong(times: Int, from: Tries = Tries()) =
      (1..times).fold(from) { tries, _ -> tries.tried(start) }

  @Test
  fun fourWrongTriesBringNoWait() {
    val tries = wrong(4)

    assertEquals(Tries(wrong = 4), tries)
    assertEquals(Duration.ZERO, tries.leftAt(start))
  }

  @Test
  fun theFifthStartsAWaitAndCountsAfresh() {
    val tries = wrong(5)

    assertEquals(Tries(wrong = 0, rounds = 1, wait = Wait(30_000, start)), tries)
    assertEquals(30.seconds, tries.leftAt(start))
    assertEquals(20.seconds, tries.leftAt(after(10)))
    assertEquals(Duration.ZERO, tries.leftAt(after(30)))
    assertEquals(Duration.ZERO, tries.leftAt(after(500)))
  }

  @Test
  fun eachFurtherRoundWaitsLonger() {
    val second = wrong(10)

    assertEquals(2, second.rounds)
    assertEquals(60.seconds, second.leftAt(start))
  }

  @Test
  fun theCountOfRoundsDoesNotOverflow() {
    val tries = Tries(wrong = 4, rounds = Int.MAX_VALUE).tried(start)

    assertEquals(Int.MAX_VALUE, tries.rounds)
  }

  @Test
  fun aWaitThatIsOverIsDroppedByTheNextTry() {
    val tries = wrong(5).tried(after(30))

    assertEquals(Tries(wrong = 1, rounds = 1), tries)
  }

  @Test
  fun aTryDuringAWaitDoesNotEndIt() {
    val tries = wrong(5).tried(after(10))

    assertEquals(20.seconds, tries.leftAt(after(10)))
  }

  @Test
  fun aRestartMakesTheWholeWaitApply() {
    val tries = wrong(5)
    val restarted = Moment(boot = 4, millis = 500_000)

    assertEquals(30.seconds, tries.leftAt(restarted))
    val again = tries.startedAgainAt(restarted)
    assertEquals(Wait(30_000, restarted), again.wait)
    assertEquals(20.seconds, again.leftAt(restarted.copy(millis = 510_000)))
  }

  @Test
  fun timeGoneBackwardsMakesTheWholeWaitApply() {
    val tries = wrong(5)
    val earlier = after(-50)

    assertEquals(30.seconds, tries.leftAt(earlier))
    assertEquals(Wait(30_000, earlier), tries.startedAgainAt(earlier).wait)
  }

  @Test
  fun startingAgainChangesNothingInTheSameStartOfThePhone() {
    val waiting = wrong(5)
    val none = wrong(2)

    assertSame(waiting, waiting.startedAgainAt(after(10)))
    assertSame(none, none.startedAgainAt(Moment(boot = 9, millis = 0)))
    assertNull(none.wait)
  }
}

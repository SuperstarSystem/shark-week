package dev.alinanova.tidalwatch.di

import app.cash.turbine.test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private val ZONE = ZoneId.of("Europe/Berlin")

@OptIn(ExperimentalCoroutinesApi::class)
class TodayTest {
  private val toFront = MutableSharedFlow<Unit>()
  private var asleep = Duration.ZERO

  /** A clock that reads [start] now and runs with the test's time, plus what the phone slept. */
  private fun TestScope.flowFrom(start: String) =
      ZonedDateTime.of(LocalDateTime.parse(start), ZONE).let { first ->
        todayFlow({ first.plus(Duration.ofMillis(currentTime)).plus(asleep) }, toFront)
      }

  private fun day(text: String) = LocalDate.parse(text)

  @Test
  fun `emits today at once and again at each midnight`() = runTest {
    flowFrom("2024-03-05T22:00").test {
      assertEquals(day("2024-03-05"), awaitItem())
      advanceTimeBy(2.hours - 1.milliseconds)
      expectNoEvents()
      advanceTimeBy(3.milliseconds)
      assertEquals(day("2024-03-06"), awaitItem())
      advanceTimeBy(24.hours)
      assertEquals(day("2024-03-07"), awaitItem())
    }
  }

  @Test
  fun `coming to the front after the date changed emits the new day`() = runTest {
    flowFrom("2024-03-05T12:00").test {
      assertEquals(day("2024-03-05"), awaitItem())
      // The wait for midnight does not see the time slept.
      asleep = Duration.ofDays(3)
      expectNoEvents()

      toFront.emit(Unit)

      assertEquals(day("2024-03-08"), awaitItem())
    }
  }

  @Test
  fun `coming to the front on the same day emits nothing`() = runTest {
    flowFrom("2024-03-05T12:00").test {
      assertEquals(day("2024-03-05"), awaitItem())

      toFront.emit(Unit)
      toFront.emit(Unit)

      expectNoEvents()
    }
  }

  @Test
  fun `a day with an hour less ends an hour sooner`() = runTest {
    // Berlin's clocks went forward on 31 March 2024.
    flowFrom("2024-03-31T00:00").test {
      assertEquals(day("2024-03-31"), awaitItem())
      advanceTimeBy(23.hours - 1.milliseconds)
      expectNoEvents()
      advanceTimeBy(3.milliseconds)
      assertEquals(day("2024-04-01"), awaitItem())
    }
  }

  @Test
  fun `a day with an hour more ends an hour later`() = runTest {
    // Berlin's clocks went back on 27 October 2024.
    flowFrom("2024-10-27T00:00").test {
      assertEquals(day("2024-10-27"), awaitItem())
      advanceTimeBy(25.hours - 1.milliseconds)
      expectNoEvents()
      advanceTimeBy(3.milliseconds)
      assertEquals(day("2024-10-28"), awaitItem())
    }
  }
}

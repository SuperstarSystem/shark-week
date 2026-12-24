package dev.alinanova.tidalwatch.core.remind

import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.predict.day
import dev.alinanova.tidalwatch.core.predict.predict
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Gaps of 28 days, so the guess is 26 March 2025. */
class HeadsUpDueTest {
  private val history = historyOf("2025-01-01", "2025-01-29", "2025-02-26")
  private val next = day("2025-03-26")
  private val on = Settings(remindersOn = true)

  private fun historyOf(vararg starts: String) = History(starts.map { SharkWeek(day(it), null) })

  private fun due(settings: Settings, today: LocalDate, log: History = history): Boolean =
      headsUpDue(predict(log.starts), log, settings, today)

  @Test
  fun onlyWithRemindersOn() {
    assertTrue(due(on, next))
    assertFalse(due(Settings(), next))
  }

  @Test
  fun onlyInsideTheWindow() {
    assertFalse(due(on, next.minusDays(4)))
    assertTrue(due(on, next.minusDays(3)))
    assertTrue(due(on, next.plusDays(3)))
    assertFalse(due(on, next.plusDays(4)))
    assertTrue(due(on.withHeadsUpDays(7), next.minusDays(7)))
  }

  @Test
  fun oncePerGuess() {
    val told = on.copy(lastNotified = next)

    assertFalse(due(told, next))
    // Another start moves the guess to 23 April.
    val later = historyOf("2025-01-01", "2025-01-29", "2025-02-26", "2025-03-26")
    assertTrue(due(told, day("2025-04-22"), later))
  }

  @Test
  fun neverWhileActive() {
    // Gaps of 15 days and 7 heads-up days: the window opens on day 8 of the latest shark week.
    val early = on.withHeadsUpDays(7)
    val open = historyOf("2025-01-01", "2025-01-16")
    val today = day("2025-01-24")

    assertFalse(due(early, today, open))
    assertTrue(due(early, today, open.withEnd(day("2025-01-20"))))
  }

  @Test
  fun neverWithoutAGuess() {
    assertFalse(due(on, next, historyOf("2025-02-26")))
  }

  private fun History.withEnd(end: LocalDate) =
      History(sharkWeeks.dropLast(1) + SharkWeek(sharkWeeks.last().start, end))
}

package dev.alinanova.tidalwatch.core.predict

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StartDetectionTest {
  private val start = day("2001-03-01")

  private fun history(
      vararg flows: Pair<LocalDate, FlowLevel?>,
      starts: List<LocalDate> = emptyList(),
      notStart: Set<LocalDate> = emptySet(),
  ) =
      History(
          sharkWeeks = starts.map { SharkWeek(it, end = null) },
          logs =
              flows.associate { (date, flow) ->
                date to DayLog(date, flow, symptoms = emptyList(), note = "")
              },
          notStart = notStart,
      )

  /** Whether a day with light flow, so many days from the only start, is uncovered. */
  private fun uncoveredAt(daysAfterStart: Long): Boolean {
    val date = start.plusDays(daysAfterStart)
    return uncoveredFlowDay(history(date to FlowLevel.LIGHT, starts = listOf(start)), date)
  }

  @Test
  fun aStartCoversTwelveDaysFromIt() {
    assertFalse(uncoveredAt(0))
    assertFalse(uncoveredAt(12))
    assertTrue(uncoveredAt(13))
  }

  @Test
  fun aStartCoversTheThreeDaysBeforeIt() {
    assertFalse(uncoveredAt(-3))
    assertTrue(uncoveredAt(-4))
  }

  @Test
  fun anyOfTheStartsCanCoverADay() {
    val date = start.plusDays(2)
    val history = history(date to FlowLevel.LIGHT, starts = listOf(start, start.plusDays(28)))

    assertFalse(uncoveredFlowDay(history, date))
  }

  @Test
  fun everyKindOfFlowCounts() {
    for (flow in listOf(FlowLevel.SPOTTING, FlowLevel.LIGHT, FlowLevel.MEDIUM, FlowLevel.HEAVY)) {
      assertTrue(uncoveredFlowDay(history(start to flow), start), flow.key)
    }
  }

  @Test
  fun aDayWithoutFlowIsNeverUncovered() {
    assertFalse(uncoveredFlowDay(history(start to FlowLevel.NONE), start))
    assertFalse(uncoveredFlowDay(history(start to null), start))
    assertFalse(uncoveredFlowDay(history(), start))
  }

  @Test
  fun aDaySaidNotToBeAStartIsNotUncovered() {
    val history = history(start to FlowLevel.SPOTTING, notStart = setOf(start))

    assertFalse(uncoveredFlowDay(history, start))
  }

  @Test
  fun aRunStartsAtItsFirstFlowDay() {
    val history =
        history(
            day("2001-02-26") to FlowLevel.LIGHT,
            day("2001-02-27") to FlowLevel.NONE,
            day("2001-02-28") to FlowLevel.SPOTTING,
            day("2001-03-01") to FlowLevel.LIGHT,
            day("2001-03-02") to FlowLevel.HEAVY,
        )

    assertEquals(day("2001-02-28"), runStart(history, day("2001-03-02")))
  }

  @Test
  fun aSingleFlowDayIsItsOwnRun() {
    assertEquals(start, runStart(history(start to FlowLevel.LIGHT), start))
  }

  @Test
  fun aRunGoesBackThroughCoveredAndDismissedDays() {
    val history =
        history(
            start to FlowLevel.LIGHT,
            start.plusDays(1) to FlowLevel.LIGHT,
            starts = listOf(start),
            notStart = setOf(start),
        )

    assertEquals(start, runStart(history, start.plusDays(1)))
  }

  @Test
  fun todayCanBeTheUncoveredDay() {
    assertEquals(start, recentUncovered(history(start to FlowLevel.LIGHT), start))
  }

  @Test
  fun theLatestOfSeveralUncoveredDaysIsPicked() {
    val history =
        history(
            start to FlowLevel.LIGHT,
            start.plusDays(1) to FlowLevel.MEDIUM,
            start.plusDays(2) to FlowLevel.NONE,
        )

    assertEquals(start.plusDays(1), recentUncovered(history, start.plusDays(2)))
  }

  @Test
  fun aDayThreeDaysAgoIsStillRecent() {
    assertEquals(start, recentUncovered(history(start to FlowLevel.SPOTTING), start.plusDays(3)))
  }

  @Test
  fun aDayFourDaysAgoIsNotRecent() {
    assertNull(recentUncovered(history(start to FlowLevel.SPOTTING), start.plusDays(4)))
  }

  @Test
  fun aDismissedDayIsPassedOverForAnEarlierOne() {
    val history =
        history(
            start to FlowLevel.LIGHT,
            start.plusDays(1) to FlowLevel.LIGHT,
            notStart = setOf(start.plusDays(1)),
        )

    assertEquals(start, recentUncovered(history, start.plusDays(1)))
  }

  @Test
  fun thereIsNoneWhenEveryFlowDayIsCovered() {
    val history = history(start to FlowLevel.LIGHT, starts = listOf(start))

    assertNull(recentUncovered(history, start.plusDays(1)))
  }

  @Test
  fun aFlowDayAfterTodayIsNotLookedAt() {
    assertNull(recentUncovered(history(start.plusDays(1) to FlowLevel.LIGHT), start))
  }
}

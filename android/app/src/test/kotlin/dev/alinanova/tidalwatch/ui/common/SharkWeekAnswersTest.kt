package dev.alinanova.tidalwatch.ui.common

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.repo.FakeLogRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private fun day(of: Int) = LocalDate.of(2024, 3, of)

class SharkWeekAnswersTest {
  private val history =
      History(
          logs =
              listOf(
                      DayLog(day(4), FlowLevel.SPOTTING, emptyList(), ""),
                      DayLog(day(5), FlowLevel.LIGHT, emptyList(), ""),
                      DayLog(day(6), FlowLevel.NONE, emptyList(), ""),
                  )
                  .associateBy { it.date }
      )

  @Test
  fun `the question starts at the first day of the run`() {
    assertEquals(StartedQuestion(day(5), day(4), FlowLevel.LIGHT), startedQuestion(history, day(5)))
    assertNull(startedQuestion(history, day(6)))
    assertNull(startedQuestion(history, day(7)))
  }

  @Test
  fun `yes adds the chosen start and marks nothing`() = runTest {
    val logs = FakeLogRepository(history)

    logs.answerStarted(startedQuestion(history, day(5))!!, day(3))

    assertEquals(listOf(day(3)), logs.history.first().starts)
    assertEquals(emptySet<LocalDate>(), logs.history.first().notStart)
  }

  @Test
  fun `not yet marks the whole run and starts nothing`() = runTest {
    val logs = FakeLogRepository(history)

    logs.answerStarted(startedQuestion(history, day(5))!!, null)

    assertEquals(setOf(day(4), day(5)), logs.history.first().notStart)
    assertEquals(emptyList<LocalDate>(), logs.history.first().starts)
  }

  private suspend fun weeks(logs: FakeLogRepository) = logs.history.first().sharkWeeks

  @Test
  fun `an end that does not fit its start is left out`() = runTest {
    val logs = FakeLogRepository()

    logs.saveRange(null, RangeAnswer.Save(RangeDays(day(4), day(3))))
    assertEquals(listOf(SharkWeek(day(4), null)), weeks(logs))

    logs.saveRange(null, RangeAnswer.Save(RangeDays(day(4), day(24))))
    assertEquals(listOf(SharkWeek(day(4), day(24))), weeks(logs))

    logs.saveRange(null, RangeAnswer.Save(RangeDays(day(4), day(25))))
    assertEquals(listOf(SharkWeek(day(4), null)), weeks(logs))
  }

  @Test
  fun `editing replaces, and clearing the end takes it away`() = runTest {
    val logs = FakeLogRepository(History(listOf(SharkWeek(day(4), day(8)))))

    logs.saveRange(day(4), RangeAnswer.Save(RangeDays(day(5), null)))

    assertEquals(listOf(SharkWeek(day(5), null)), weeks(logs))
  }

  @Test
  fun `remove takes the edited shark week away`() = runTest {
    val logs = FakeLogRepository(History(listOf(SharkWeek(day(4), day(8)))))

    logs.saveRange(null, RangeAnswer.Remove)
    assertEquals(1, weeks(logs).size)

    logs.saveRange(day(4), RangeAnswer.Remove)
    assertEquals(emptyList<SharkWeek>(), weeks(logs))
  }
}

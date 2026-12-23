package dev.alinanova.tidalwatch.core.repo

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

private val MARCH_1 = LocalDate.parse("2026-03-01")
private val MARCH_5 = LocalDate.parse("2026-03-05")
private val MARCH_6 = LocalDate.parse("2026-03-06")
private val APRIL_2 = LocalDate.parse("2026-04-02")

private val LOGGED = DayLog(MARCH_1, FlowLevel.LIGHT, listOf("cramps"), "a note")

/** Two shark weeks, one with an end, a logged day and a not-a-start answer. */
private val SOME =
    History(
        sharkWeeks = listOf(SharkWeek(MARCH_1, MARCH_5), SharkWeek(APRIL_2, null)),
        logs = mapOf(MARCH_1 to LOGGED),
        notStart = setOf(MARCH_6),
    )

class FakeLogRepositoryTest {
  @Test
  fun startsEmptyOrWithWhatItIsGiven() {
    assertEquals(History(), now(FakeLogRepository()))
    assertEquals(SOME, now(FakeLogRepository(SOME)))
  }

  @Test
  fun emitsAfterEachChange() {
    val repo = FakeLogRepository()
    val day = DayLog(MARCH_1, FlowLevel.LIGHT, emptyList(), "")

    val seen =
        emissions(repo.history) {
          repo.addStart(MARCH_1)
          repo.setEnd(MARCH_1, MARCH_5)
          repo.saveDay(day)
          repo.clearDay(MARCH_1)
          repo.changeSharkWeek(MARCH_1, APRIL_2, null)
          repo.markNotStart(listOf(MARCH_6))
          repo.removeSharkWeek(APRIL_2)
          repo.replaceAll(SOME)
          repo.deleteEverything()
        }

    val ended = listOf(SharkWeek(MARCH_1, MARCH_5))
    val moved = listOf(SharkWeek(APRIL_2, null))
    val not = setOf(MARCH_6)
    assertEquals(
        listOf(
            History(),
            History(listOf(SharkWeek(MARCH_1, null))),
            History(ended),
            History(ended, mapOf(MARCH_1 to day)),
            History(ended),
            History(moved),
            History(moved, notStart = not),
            History(notStart = not),
            SOME,
            History(),
        ),
        seen,
    )
  }

  @Test
  fun saveDayReplacesTheLogOfThatDateOnly() {
    val other = DayLog(MARCH_5, null, listOf("tired"), "")
    val changed = DayLog(MARCH_1, FlowLevel.HEAVY, emptyList(), "")

    val after =
        after(SOME) {
          saveDay(other)
          saveDay(changed)
        }

    assertEquals(mapOf(MARCH_1 to changed, MARCH_5 to other), after.logs)
    assertEquals(SOME.sharkWeeks, after.sharkWeeks)
    assertEquals(SOME.notStart, after.notStart)
  }

  @Test
  fun saveDayKeepsADayWithOnlyOneThingInIt() {
    val days =
        listOf(
            DayLog(MARCH_1, FlowLevel.NONE, emptyList(), ""),
            DayLog(MARCH_5, null, listOf("tired"), ""),
            DayLog(MARCH_6, null, emptyList(), " "),
        )

    val after = after(History()) { days.forEach { saveDay(it) } }

    assertEquals(days.associateBy { it.date }, after.logs)
  }

  @Test
  fun savingAnEmptyDayRemovesIt() {
    val empty = DayLog(MARCH_1, null, emptyList(), "")

    assertEquals(emptyMap<LocalDate, DayLog>(), after(SOME) { saveDay(empty) }.logs)
    assertEquals(History(), after(History()) { saveDay(empty) })
  }

  @Test
  fun clearDayRemovesTheLogAndNothingElse() {
    val after = after(SOME) { clearDay(MARCH_1) }

    assertEquals(History(SOME.sharkWeeks, notStart = SOME.notStart), after)
    assertEquals(SOME, after(SOME) { clearDay(MARCH_5) })
  }

  @Test
  fun addStartKeepsTheEndOfAStartThatIsThere() {
    assertEquals(SOME, after(SOME) { addStart(MARCH_1) })
    assertEquals(
        listOf(MARCH_1, MARCH_6, APRIL_2),
        after(SOME) { addStart(MARCH_6) }.starts,
    )
  }

  @Test
  fun setEndSetsAndTakesAwayTheEnd() {
    val after =
        after(SOME) {
          setEnd(MARCH_1, null)
          setEnd(APRIL_2, MARCH_1)
        }

    // An end before its start is kept: the caller checks what it passes.
    assertEquals(
        listOf(SharkWeek(MARCH_1, null), SharkWeek(APRIL_2, MARCH_1)),
        after.sharkWeeks,
    )
  }

  @Test
  fun setEndWithoutThatStartChangesNothing() {
    assertEquals(SOME, after(SOME) { setEnd(MARCH_5, MARCH_6) })
  }

  @Test
  fun changeSharkWeekMovesASharkWeek() {
    val after = after(SOME) { changeSharkWeek(MARCH_1, MARCH_5, MARCH_6) }

    assertEquals(
        listOf(SharkWeek(MARCH_5, MARCH_6), SharkWeek(APRIL_2, null)),
        after.sharkWeeks,
    )
    assertEquals(SOME.logs, after.logs)
    assertEquals(SOME.notStart, after.notStart)
  }

  @Test
  fun changeSharkWeekCanChangeOnlyTheEnd() {
    val after = after(SOME) { changeSharkWeek(MARCH_1, MARCH_1, null) }

    assertEquals(listOf(SharkWeek(MARCH_1, null), SharkWeek(APRIL_2, null)), after.sharkWeeks)
  }

  @Test
  fun changeSharkWeekOntoAnotherStartReplacesItsEnd() {
    val moved = after(SOME) { changeSharkWeek(APRIL_2, MARCH_1, null) }
    val added = after(SOME) { changeSharkWeek(null, MARCH_1, MARCH_6) }

    assertEquals(listOf(SharkWeek(MARCH_1, null)), moved.sharkWeeks)
    assertEquals(
        listOf(SharkWeek(MARCH_1, MARCH_6), SharkWeek(APRIL_2, null)),
        added.sharkWeeks,
    )
  }

  @Test
  fun changeSharkWeekWithNoOldOneAddsOne() {
    val week = SharkWeek(MARCH_6, APRIL_2)
    val expected = listOf(SOME.sharkWeeks.first(), week, SOME.sharkWeeks.last())

    for (oldStart in listOf(null, MARCH_5)) {
      val after = after(SOME) { changeSharkWeek(oldStart, week.start, week.end) }

      assertEquals(expected, after.sharkWeeks)
    }
  }

  @Test
  fun removeSharkWeekKeepsTheLogs() {
    val after = after(SOME) { removeSharkWeek(MARCH_1) }

    assertEquals(History(listOf(SharkWeek(APRIL_2, null)), SOME.logs, SOME.notStart), after)
    assertEquals(SOME, after(SOME) { removeSharkWeek(MARCH_5) })
  }

  @Test
  fun markNotStartAddsToTheDatesRemembered() {
    val after = after(SOME) { markNotStart(listOf(MARCH_5, MARCH_6)) }

    assertEquals(setOf(MARCH_5, MARCH_6), after.notStart)
    assertEquals(SOME.sharkWeeks, after.sharkWeeks)
    assertEquals(SOME.logs, after.logs)
  }

  @Test
  fun replaceAllLeavesNothingOfWhatWasThere() {
    val other = History(listOf(SharkWeek(MARCH_6, null)))

    assertEquals(other, after(SOME) { replaceAll(other) })
  }

  @Test
  fun deleteEverythingLeavesNothing() {
    assertEquals(History(), after(SOME) { deleteEverything() })
  }

  private fun now(repo: LogRepository): History = runBlocking { repo.history.first() }

  /** What is logged after [change] to a repository that held [initial]. */
  private fun after(initial: History, change: suspend LogRepository.() -> Unit): History {
    val repo = FakeLogRepository(initial)
    runBlocking { repo.change() }
    return now(repo)
  }
}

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
  fun whatItStartsWithIsKeptAsDaysAlwaysAre() {
    val repeated = LOGGED.copy(symptoms = listOf("cramps", "cramps"))
    val empty = DayLog(MARCH_5, null, emptyList(), "")
    val given = History(logs = mapOf(MARCH_1 to repeated, MARCH_5 to empty))

    assertEquals(History(logs = mapOf(MARCH_1 to LOGGED)), now(FakeLogRepository(given)))
  }

  private fun now(repo: LogRepository): History = runBlocking { repo.history.first() }
}

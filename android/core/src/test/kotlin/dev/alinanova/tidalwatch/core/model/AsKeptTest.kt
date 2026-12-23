package dev.alinanova.tidalwatch.core.model

import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

private val MARCH_1 = LocalDate.parse("2026-03-01")
private val MARCH_2 = LocalDate.parse("2026-03-02")

class AsKeptTest {
  @Test
  fun aRepeatedSymptomIsDroppedAndTheOrderStays() {
    val log = DayLog(MARCH_1, null, listOf("tired", "cramps", "tired"), "")

    assertEquals(listOf("tired", "cramps"), log.asKept()?.symptoms)
  }

  @Test
  fun anEmptyDayIsNotKept() {
    assertNull(DayLog(MARCH_1, null, emptyList(), "").asKept())
  }

  @Test
  fun aHistoryKeepsItsWeeksAndAnswersAndEveryDayAsItIsKept() {
    val weeks = listOf(SharkWeek(MARCH_1, null))
    val log = DayLog(MARCH_1, FlowLevel.NONE, listOf("tired", "tired"), "")
    val empty = DayLog(MARCH_2, null, emptyList(), "")
    val given = History(weeks, mapOf(MARCH_1 to log, MARCH_2 to empty), setOf(MARCH_2))

    val once = log.copy(symptoms = listOf("tired"))
    assertEquals(History(weeks, mapOf(MARCH_1 to once), setOf(MARCH_2)), given.asKept())
  }
}

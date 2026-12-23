package dev.alinanova.tidalwatch.core.tips

import dev.alinanova.tidalwatch.core.date
import dev.alinanova.tidalwatch.core.dates
import dev.alinanova.tidalwatch.core.ends
import dev.alinanova.tidalwatch.core.goldenCases
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.string
import dev.alinanova.tidalwatch.core.strings
import java.time.LocalDate
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory

class SummaryGoldenTest {
  private val cases = goldenCases("summary.json")

  @Test
  fun hasEnoughCases() {
    assertTrue(cases.size >= 100) { "only ${cases.size} cases" }
  }

  @TestFactory
  fun everyCaseMatchesTheWebApp(): List<DynamicTest> = cases.map { case ->
    val name = case.getValue("name").string()
    dynamicTest(name) { check(name, case) }
  }

  private fun check(name: String, case: JsonObject) {
    assertEquals(
        setOf("name", "today", "includeNotes", "gear", "starts", "ends", "logs", "summary"),
        case.keys,
    )
    val ends = case.getValue("ends").ends()
    val logs =
        case.getValue("logs").jsonObject.entries.associate { (key, log) ->
          val date = LocalDate.parse(key)
          date to dayLog(date, log.jsonObject)
        }
    val history = History(case.getValue("starts").dates().map { SharkWeek(it, ends[it]) }, logs)
    val settings =
        Settings(
            gear = case.getValue("gear").strings(),
            includeNotes = case.getValue("includeNotes").jsonPrimitive.boolean,
        )

    assertEquals(
        case.getValue("summary").string(),
        buildSummary(history, settings, case.getValue("today").date()),
    ) {
      "buildSummary, case '$name'"
    }
  }

  private fun dayLog(date: LocalDate, log: JsonObject): DayLog {
    assertEquals(setOf("flow", "symptoms", "note"), log.keys)
    val flow = log.getValue("flow").string()
    return DayLog(
        date,
        // The web app writes "" for a day with no flow.
        if (flow.isEmpty()) null else checkNotNull(FlowLevel.fromKey(flow)),
        log.getValue("symptoms").strings(),
        log.getValue("note").string(),
    )
  }
}

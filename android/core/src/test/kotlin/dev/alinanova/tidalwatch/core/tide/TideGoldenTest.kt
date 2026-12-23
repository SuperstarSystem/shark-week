package dev.alinanova.tidalwatch.core.tide

import dev.alinanova.tidalwatch.core.date
import dev.alinanova.tidalwatch.core.dates
import dev.alinanova.tidalwatch.core.ends
import dev.alinanova.tidalwatch.core.goldenCases
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.string
import java.time.LocalDate
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory

class TideGoldenTest {
  private val cases = goldenCases("tide.json")

  @Test
  fun hasEnoughCasesAndEveryFixedLevel() {
    assertTrue(cases.size >= 200) { "only ${cases.size} cases" }
    val levels = cases.map { it.level() }.toSet()
    assertTrue(levels.containsAll(listOf(1.0, 0.9, 0.6, 0.3, 0.15, 0.1))) { "levels: $levels" }
    assertTrue(levels.any { it > 0.1 && it < 0.9 && it !in listOf(0.15, 0.3, 0.6) }) { "no curve" }
  }

  @TestFactory
  fun everyCaseMatchesTheWebApp(): List<DynamicTest> = cases.map { case ->
    val name = case.getValue("name").string()
    dynamicTest(name) {
      assertEquals(
          setOf("name", "today", "starts", "ends", "logs", "level"),
          case.keys,
      )
      assertEquals(
          case.level(),
          tideLevel(history(case), case.getValue("today").date()),
          TOLERANCE,
      ) {
        "tideLevel, case '$name'"
      }
    }
  }

  private fun JsonObject.level(): Double = getValue("level").jsonPrimitive.double

  private fun history(case: JsonObject): History {
    val ends = case.getValue("ends").ends()
    val logs =
        case.getValue("logs").jsonObject.map { (key, flow) ->
          val date = LocalDate.parse(key)
          date to DayLog(date, flow(flow.string()), symptoms = emptyList(), note = "")
        }
    return History(case.getValue("starts").dates().map { SharkWeek(it, ends[it]) }, logs.toMap())
  }

  /** The web app writes "" for a day with no flow. */
  private fun flow(key: String): FlowLevel? =
      if (key.isEmpty()) null else checkNotNull(FlowLevel.fromKey(key)) { "unknown flow $key" }

  private companion object {
    const val TOLERANCE = 1e-9
  }
}

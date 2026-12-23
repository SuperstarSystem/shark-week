package dev.alinanova.tidalwatch.core.remind

import dev.alinanova.tidalwatch.core.date
import dev.alinanova.tidalwatch.core.dates
import dev.alinanova.tidalwatch.core.ends
import dev.alinanova.tidalwatch.core.goldenCases
import dev.alinanova.tidalwatch.core.model.CheckinMode
import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.model.SharkWeek
import dev.alinanova.tidalwatch.core.string
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory

class CheckinGoldenTest {
  private val cases = goldenCases("checkin.json")

  @Test
  fun hasEnoughCasesAndEveryAnswer() {
    assertTrue(cases.size >= 200) { "only ${cases.size} cases" }
    assertEquals(setOf(null, Checkin.SHARK, Checkin.OTHER), cases.map { it.answer() }.toSet())
  }

  @TestFactory
  fun everyCaseMatchesTheWebApp(): List<DynamicTest> = cases.map { case ->
    val name = case.getValue("name").string()
    dynamicTest(name) { check(name, case) }
  }

  private fun check(name: String, case: JsonObject) {
    assertEquals(
        setOf(
            "name",
            "today",
            "hour",
            "random",
            "mode",
            "lastCheckin",
            "starts",
            "ends",
            "loggedDays",
            "list",
        ),
        case.keys,
    )
    val ends = case.getValue("ends").ends()
    val logs =
        case.getValue("loggedDays").dates().associateWith {
          DayLog(it, flow = null, symptoms = emptyList(), note = "")
        }
    val history = History(case.getValue("starts").dates().map { SharkWeek(it, ends[it]) }, logs)
    val settings =
        Settings(
            checkin = checkNotNull(CheckinMode.fromKey(case.getValue("mode").string())),
            lastCheckin = case.getValue("lastCheckin").takeUnless { it == JsonNull }?.date(),
        )

    val answer =
        checkinDue(
            history,
            settings,
            today = case.getValue("today").date(),
            hour = case.getValue("hour").jsonPrimitive.int,
            random = case.getValue("random").jsonPrimitive.double,
        )

    assertEquals(case.answer(), answer) { "checkinDue, case '$name'" }
  }

  private fun JsonObject.answer(): Checkin? =
      when (val list = getValue("list").takeUnless { it == JsonNull }?.string()) {
        null -> null
        "shark" -> Checkin.SHARK
        "other" -> Checkin.OTHER
        else -> error("unknown list: $list")
      }
}

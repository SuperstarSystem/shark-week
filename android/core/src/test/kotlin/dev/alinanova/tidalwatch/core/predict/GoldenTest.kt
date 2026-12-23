package dev.alinanova.tidalwatch.core.predict

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.SharkWeek
import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory

/**
 * Compares the Kotlin with what the web app's own code answered for the same made-up input.
 * The file is written by android/tools/golden/generate.mjs. Every field is read with a lookup
 * that fails when the field is missing, so that no comparison can pass by being skipped.
 */
class GoldenTest {
    private val golden: JsonObject = Json.parseToJsonElement(
        checkNotNull(javaClass.getResource("/golden/predict.json")) { "golden/predict.json is missing" }
            .readText(),
    ).jsonObject

    private val histories = golden.getValue("histories").jsonArray.map { it.jsonObject }
    private val defaults = golden.getValue("defaultSymptoms").strings()

    @Test
    fun hasEnoughHistoriesAndEveryKindOfAnswer() {
        assertTrue(histories.size >= 300) { "only ${histories.size} histories" }
        assertTrue(defaults.isNotEmpty()) { "no default symptoms" }
        val kinds = histories.map { it.getValue("predict").jsonObject.getValue("kind").string() }.toSet()
        assertEquals(setOf("none", "need-more", "ok"), kinds)
        assertTrue(histories.any { it.getValue("symptomHints").jsonArray.isNotEmpty() }) { "no hints" }
        assertTrue(histories.any { it.getValue("symptomHintsAfter").jsonArray.isNotEmpty() }) { "no after hints" }
    }

    @TestFactory
    fun everyHistoryMatchesTheWebApp(): List<DynamicTest> = histories.map { history ->
        val name = history.getValue("name").string()
        dynamicTest(name) { check(name, history) }
    }

    private fun check(name: String, history: JsonObject) {
        val starts = history.getValue("starts").jsonArray.map { it.date() }
        val ends = history.getValue("ends").jsonObject
            .map { (start, end) -> LocalDate.parse(start) to end.date() }
            .toMap()
        val logs = history.getValue("logs").jsonObject
            .map { (key, symptoms) ->
                val date = LocalDate.parse(key)
                date to DayLog(date, flow = null, symptoms = symptoms.strings(), note = "")
            }
            .toMap()
        val sharkWeeks = starts.map { SharkWeek(it, ends[it]) }

        assertEquals(prediction(history.getValue("predict").jsonObject), predict(starts)) {
            "predict, history '$name'"
        }
        assertEquals(hints(history.getValue("symptomHints")), symptomHints(starts, logs)) {
            "symptomHints, history '$name'"
        }
        assertEquals(hints(history.getValue("symptomHintsAfter")), symptomHintsAfter(sharkWeeks, logs)) {
            "symptomHintsAfter, history '$name'"
        }
        val mostUsed = history.getValue("mostUsedSymptoms").jsonObject
        for (n in listOf(3, 6)) {
            assertEquals(mostUsed.getValue("$n").strings(), mostUsedSymptoms(logs, n, defaults)) {
                "mostUsedSymptoms($n), history '$name'"
            }
        }
    }

    @Test
    fun factOfTheDayMatchesTheWebApp() {
        val section = golden.getValue("factOfDay").jsonObject
        val items = section.getValue("items").strings()
        val cases = section.getValue("cases").jsonArray.map { it.jsonObject }

        assertTrue(cases.size >= 30) { "only ${cases.size} factOfDay cases" }
        for (case in cases) {
            val date = case.getValue("date").date()
            assertEquals(case.getValue("item").string(), factOfDay(date, items)) { "factOfDay, $date" }
        }
    }

    private fun prediction(json: JsonObject): Prediction =
        when (val kind = json.getValue("kind").string()) {
            "none" -> Prediction.None.also { assertFields(json, "kind") }
            "need-more" -> {
                assertFields(json, "kind", "last")
                Prediction.NeedMore(json.getValue("last").date())
            }
            "ok" -> {
                assertFields(json, "kind", "last", "median", "gaps", "next", "low", "high")
                Prediction.Ok(
                    last = json.getValue("last").date(),
                    median = json.getValue("median").jsonPrimitive.int,
                    gaps = json.getValue("gaps").jsonArray.map { it.jsonPrimitive.int },
                    next = json.getValue("next").date(),
                    low = json.getValue("low").date(),
                    high = json.getValue("high").date(),
                )
            }
            else -> error("unknown kind of prediction: $kind")
        }

    private fun hints(json: JsonElement): List<SymptomHint> = json.jsonArray.map { item ->
        val hint = item.jsonObject
        assertFields(hint, "name", "off", "hit", "seen")
        SymptomHint(
            name = hint.getValue("name").string(),
            offset = hint.getValue("off").jsonPrimitive.int,
            hits = hint.getValue("hit").jsonPrimitive.int,
            seen = hint.getValue("seen").jsonPrimitive.int,
        )
    }

    /** A field the web app has and this test does not read would go unchecked. */
    private fun assertFields(json: JsonObject, vararg fields: String) {
        assertEquals(fields.toSet(), json.keys) { "fields of $json" }
    }

    private fun JsonElement.string(): String {
        val primitive = jsonPrimitive
        check(primitive.isString) { "not a string: $primitive" }
        return primitive.content
    }

    private fun JsonElement.date(): LocalDate = LocalDate.parse(string())

    private fun JsonElement.strings(): List<String> = jsonArray.map { it.string() }
}

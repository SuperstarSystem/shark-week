package dev.alinanova.tidalwatch.core

import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The cases of a golden file written by android/tools/golden/generate.mjs. */
fun goldenCases(file: String): List<JsonObject> {
  val resource = checkNotNull(object {}.javaClass.getResource("/golden/$file")) { "no $file" }
  return Json.parseToJsonElement(resource.readText()).jsonObject.getValue("cases").jsonArray.map {
    it.jsonObject
  }
}

fun JsonElement.string(): String {
  val primitive = jsonPrimitive
  check(primitive.isString) { "not a string: $primitive" }
  return primitive.content
}

fun JsonElement.date(): LocalDate = LocalDate.parse(string())

fun JsonElement.strings(): List<String> = jsonArray.map { it.string() }

fun JsonElement.dates(): List<LocalDate> = jsonArray.map { it.date() }

/** An object of start dates and their end dates. */
fun JsonElement.ends(): Map<LocalDate, LocalDate> =
    jsonObject.map { (start, end) -> LocalDate.parse(start) to end.date() }.toMap()

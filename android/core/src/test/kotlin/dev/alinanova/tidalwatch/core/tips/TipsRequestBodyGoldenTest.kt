package dev.alinanova.tidalwatch.core.tips

import dev.alinanova.tidalwatch.core.goldenCases
import dev.alinanova.tidalwatch.core.model.TipsModel
import dev.alinanova.tidalwatch.core.string
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory

class TipsRequestBodyGoldenTest {
  @TestFactory
  fun everyBodyMatchesTheWebApp(): List<DynamicTest> =
      goldenCases("request.json").map { case ->
        val name = case.getValue("name").string()
        dynamicTest(name) {
          val model = checkNotNull(TipsModel.fromKey(case.getValue("model").string()))

          val body = tipsRequestBody(model, case.getValue("userMessage").string())

          assertEquals(case.getValue("body").jsonObject, Json.parseToJsonElement(body)) {
            "case '$name'"
          }
        }
      }
}

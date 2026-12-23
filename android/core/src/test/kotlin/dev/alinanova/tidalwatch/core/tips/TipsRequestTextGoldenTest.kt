package dev.alinanova.tidalwatch.core.tips

import dev.alinanova.tidalwatch.core.goldenCases
import dev.alinanova.tidalwatch.core.model.TipsModel
import dev.alinanova.tidalwatch.core.string
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory

class TipsRequestTextGoldenTest {
  private val cases = goldenCases("request.json")

  @Test
  fun hasEveryModelWithAndWithoutEarlierTipsAndNotes() {
    val seen =
        cases
            .map {
              Triple(
                  it.getValue("model").string(),
                  it.getValue("alreadyGiven").string().isNotEmpty(),
                  it.getValue("includeNotes").jsonPrimitive.boolean,
              )
            }
            .toSet()

    assertEquals(TipsModel.entries.map { it.key }.toSet(), seen.map { it.first }.toSet())
    assertTrue(seen.size == TipsModel.entries.size * 2 * 2) { "$seen" }
  }

  @TestFactory
  fun everyCaseMatchesTheWebApp(): List<DynamicTest> = cases.map { case ->
    val name = case.getValue("name").string()
    dynamicTest(name) {
      val text =
          tipsRequestText(
              case.getValue("summary").string(),
              case.getValue("alreadyGiven").string(),
          )

      assertEquals(case.getValue("userMessage").string(), text) { "case '$name'" }
      // The recorded message is the one in the body the web app would have sent.
      val body = case.getValue("body").jsonObject
      assertEquals(case.getValue("model").string(), body.getValue("model").string())
      val message = body.getValue("messages").jsonArray.single().jsonObject
      assertEquals(text, message.getValue("content").string())
    }
  }
}

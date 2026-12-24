package dev.alinanova.tidalwatch.tips

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Answers of success in shapes the web app's cases do not have, through the library's parser. */
@RunWith(RobolectricTestRunner::class)
class TipsAnswerShapeTest {
  private fun answerTo(body: String): TipsAnswer = FakeServer {
    it.send(response(200, body))
  }
      .use { server -> AnthropicTipsClient.forTest(server.url, LIMITS).ask() }

  private fun answerWith(content: String) = answerTo("""{"stop_reason":"end_turn",$content}""")

  @Test
  fun `text parts are joined and trimmed, and nothing else is shown`() {
    val content =
        """"content":[{"type":"thinking","thinking":"no"},{"type":"text","text":"  Rest.\n"},""" +
            """{"type":"text","text":"Drink water. "}]"""

    assertEquals(TipsAnswer.Tips("Rest.\nDrink water."), answerWith(content))
  }

  @Test
  fun `an answer with no text is declined`() {
    val contents =
        listOf(
            """"content":[]""",
            """"content":null""",
            """"id":1""",
            """"content":[1,{"type":"text","text":7}]""",
            """"content":[{"type":"text","text":" \n "}]""",
        )

    for (content in contents) {
      assertEquals(content, TipsAnswer.Declined, answerWith(content))
    }
  }

  @Test
  fun `what is not an answer is a failure`() {
    val bodies =
        listOf("", "<html>made up</html>", """{"content":""", "[]", "null", "\"text\"") +
            """{"content":"text"}""" +
            "[".repeat(100_000)

    for (body in bodies) {
      assertEquals(body.take(40), TipsAnswer.Failed(connection = true), answerTo(body))
    }
  }
}

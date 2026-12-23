package dev.alinanova.tidalwatch.core.tips

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TipsReplyTest {
  private fun words(content: String) = readTipsReply("""{"stop_reason":"end_turn",$content}""")

  @Test
  fun joinsTheTextPartsAndTrimsThem() {
    val content =
        """"content":[{"type":"thinking","thinking":"no"},{"type":"text","text":"  Rest.\n"},""" +
            """{"type":"text","text":"Drink water. "}]"""

    assertEquals(TipsReply.Words("Rest.\nDrink water."), words(content))
  }

  @Test
  fun aRefusalComesBeforeItsText() {
    val body = """{"stop_reason":"refusal","content":[{"type":"text","text":"made up"}]}"""

    assertEquals(TipsReply.NoWords, readTipsReply(body))
  }

  @Test
  fun noTextIsNoWords() {
    for (content in listOf("\"content\":[]", "\"content\":null", "\"id\":1")) {
      assertEquals(TipsReply.NoWords, words(content), content)
    }
    assertEquals(TipsReply.NoWords, words(""""content":[1,{"type":"text","text":7}]"""))
    assertEquals(TipsReply.NoWords, words(""""content":[{"type":"text","text":" \n "}]"""))
  }

  @Test
  fun whatIsNotAnAnswerIsUnreadable() {
    val bodies =
        listOf("", "<html>made up</html>", "{\"content\":", "[]", "null", "\"text\"") +
            "{\"content\":\"text\"}" +
            "[".repeat(100_000)

    for (body in bodies) {
      assertEquals(TipsReply.Unreadable, readTipsReply(body), body.take(40))
    }
  }
}

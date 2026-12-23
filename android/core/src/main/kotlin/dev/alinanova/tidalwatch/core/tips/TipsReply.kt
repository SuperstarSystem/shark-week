package dev.alinanova.tidalwatch.core.tips

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What an answer of status 200 holds. */
sealed interface TipsReply {
  /** Claude's words, trimmed and not empty. */
  data class Words(val text: String) : TipsReply

  /** Claude declined, or sent no text. */
  data object NoWords : TipsReply

  /** Not an answer that can be read. */
  data object Unreadable : TipsReply
}

/**
 * Reads the body of an answer as the web app does. A refusal is looked for before the content, so
 * that text sent along with one is never shown. Nothing of a body that cannot be read is kept: a
 * parser's message would quote it.
 */
fun readTipsReply(body: String): TipsReply {
  val answer = parsed(body) as? JsonObject
  return when {
    answer == null -> TipsReply.Unreadable
    answer["stop_reason"].string() == "refusal" -> TipsReply.NoWords
    else -> words(answer["content"])
  }
}

private fun parsed(body: String): JsonElement? =
    try {
      Json.parseToJsonElement(body)
    } catch (expected: SerializationException) {
      null
    } catch (expected: StackOverflowError) {
      // Thousands of brackets inside each other.
      null
    }

private fun words(content: JsonElement?): TipsReply =
    when (content) {
      null,
      JsonNull -> TipsReply.NoWords
      is JsonArray -> {
        val text =
            content
                .filterIsInstance<JsonObject>()
                .filter { it["type"].string() == "text" }
                .joinToString("") { it["text"].string().orEmpty() }
                .trim()
        if (text.isEmpty()) TipsReply.NoWords else TipsReply.Words(text)
      }
      else -> TipsReply.Unreadable
    }

private fun JsonElement?.string(): String? =
    (this as? JsonPrimitive)?.takeIf { it.isString }?.content

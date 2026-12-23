package dev.alinanova.tidalwatch.core.tips

import dev.alinanova.tidalwatch.core.model.TipsModel
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

private const val MAX_TOKENS = 2000

/**
 * The JSON body of a tips request, field by field what the web app sends; a golden test compares
 * them. [text] is the user message, made by [tipsRequestText].
 */
fun tipsRequestBody(model: TipsModel, text: String): String = buildJsonObject {
  put("model", model.key)
  put("max_tokens", MAX_TOKENS)
  putJsonObject("output_config") { put("effort", "low") }
  put("system", TIPS_SYSTEM)
  putJsonArray("messages") {
    addJsonObject {
      put("role", "user")
      put("content", text)
    }
  }
}
    .toString()

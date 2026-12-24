package dev.alinanova.tidalwatch.core.tips

/**
 * The user message of a tips request, word for word as the web app sends it: the [summary] of
 * `buildSummary`, and for more tips also the ones [alreadyGiven], so that they are not repeated.
 * [answerIn] is the English name of another language to answer in, one line under the summary, or
 * null when the app is in English.
 */
fun tipsRequestText(summary: String, alreadyGiven: String, answerIn: String? = null): String {
  val asked = if (answerIn == null) summary else "$summary\nAnswer in $answerIn."
  return if (alreadyGiven.isEmpty()) asked
  else
      asked +
          "\n\nTips already given today. Give different ones and do not repeat these:\n" +
          alreadyGiven
}

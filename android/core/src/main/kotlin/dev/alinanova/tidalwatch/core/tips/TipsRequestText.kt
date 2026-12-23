package dev.alinanova.tidalwatch.core.tips

/**
 * The user message of a tips request, word for word as the web app sends it: the [summary] of
 * `buildSummary`, and for more tips also the ones [alreadyGiven], so that they are not repeated.
 */
fun tipsRequestText(summary: String, alreadyGiven: String): String =
    if (alreadyGiven.isEmpty()) summary
    else
        summary +
            "\n\nTips already given today. Give different ones and do not repeat these:\n" +
            alreadyGiven

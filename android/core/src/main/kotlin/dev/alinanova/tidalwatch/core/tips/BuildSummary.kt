package dev.alinanova.tidalwatch.core.tips

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.predict.Prediction
import dev.alinanova.tidalwatch.core.predict.activeStart
import dev.alinanova.tidalwatch.core.predict.predict
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** The days before today that the summary looks back on. */
private const val DAYS_BACK = 7

/** With fewer counted gaps than this, the guess is called unsure. */
private const val STEADY_GAPS = 3

/**
 * The web app's `buildSummary`: what a tips request says about the user. This text leaves the
 * phone, so it holds only what the web app's does, with notes only when [Settings.includeNotes] is
 * on.
 */
fun buildSummary(history: History, settings: Settings, today: LocalDate): String {
  val lines = mutableListOf("Today: $today", activeLine(history, today), predictionLine(history))
  for (ago in 0..DAYS_BACK) {
    val date = today.minusDays(ago.toLong())
    val log = history.logs[date]
    if (log != null) {
      val label = if (ago == 0) "Today" else date.toString()
      lines += dayLine(label, log, settings.includeNotes)
    } else if (ago == 0) {
      lines += "Today: nothing logged."
    }
  }
  lines += "Things I wear or use: " + settings.gear.joinToString(", ").ifEmpty { "nothing listed" }
  return lines.joinToString("\n")
}

private fun activeLine(history: History, today: LocalDate): String {
  val active = activeStart(history, today) ?: return "Shark week is not active right now."
  return "Shark week is active, day ${ChronoUnit.DAYS.between(active, today) + 1}."
}

private fun predictionLine(history: History): String {
  val guess =
      predict(history.starts) as? Prediction.Ok ?: return "No prediction yet (not enough logged)."
  val count = guess.gaps.size
  val gaps = if (count == 1) "1 gap" else "$count gaps"
  val sureness = if (count < STEADY_GAPS) "not very sure" else "fairly steady"
  return "Predicted next start: ${guess.next} (range ${guess.low} to ${guess.high}, " +
      "based on $gaps, so $sureness)."
}

private fun dayLine(label: String, log: DayLog, includeNotes: Boolean): String {
  val flow = log.flow?.key ?: "not logged"
  val symptoms = log.symptoms.joinToString(", ").ifEmpty { "none" }
  val note = if (includeNotes && log.note.isNotEmpty()) "; note: ${log.note}" else ""
  return "$label: flow $flow; symptoms: $symptoms$note"
}

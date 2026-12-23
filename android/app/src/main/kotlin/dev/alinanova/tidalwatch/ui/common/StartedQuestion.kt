package dev.alinanova.tidalwatch.ui.common

import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.predict.runStart
import dev.alinanova.tidalwatch.core.repo.LogRepository
import java.time.LocalDate

/** "Did shark week start?" about [day], whose run of flow days began on [first]. */
data class StartedQuestion(val day: LocalDate, val first: LocalDate, val flow: FlowLevel)

/** The question to ask about [day], or null if it has no flow. */
fun startedQuestion(history: History, day: LocalDate): StartedQuestion? {
  val log = history.logs[day]?.takeIf { it.hasFlow }
  return log?.flow?.let { StartedQuestion(day, runStart(history, day), it) }
}

/**
 * Keeps the answer to [question]. A [start] is "yes"; null is "not yet", which marks each day of
 * the run as no start, so that they are not asked about again.
 */
suspend fun LogRepository.answerStarted(question: StartedQuestion, start: LocalDate?) {
  if (start != null) {
    addStart(start)
  } else {
    markNotStart(
        generateSequence(question.first) { it.plusDays(1) }
            .takeWhile { it <= question.day }
            .toList()
    )
  }
}

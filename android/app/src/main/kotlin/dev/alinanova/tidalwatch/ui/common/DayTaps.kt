package dev.alinanova.tidalwatch.ui.common

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.repo.LogRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/** A tap on a flow chip: the web app's `toggleFlow`. The selected one clears the flow. */
suspend fun LogRepository.toggleFlow(day: LocalDate, level: FlowLevel) =
    updateDay(day) {
      val log = it ?: blankDay(day)
      log.copy(flow = level.takeIf { tapped -> tapped != log.flow })
    }

/** A tap on a symptom chip: the web app's `toggleSym`. */
suspend fun LogRepository.toggleSymptom(day: LocalDate, name: String) =
    updateDay(day) {
      val log = it ?: blankDay(day)
      val had = name in log.symptoms
      log.copy(symptoms = if (had) log.symptoms - name else log.symptoms + name)
    }

/**
 * What follows a change to [day], in the same place in the queue of saves: a splash if the day is
 * still logged. Gives the history with the change in it.
 */
suspend fun LogRepository.afterTap(day: LocalDate, splashes: Splashes): History {
  val history = history.first()
  if (day in history.logs) splashes.show()
  return history
}

private fun blankDay(day: LocalDate) = DayLog(day, null, emptyList(), "")

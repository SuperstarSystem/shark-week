package dev.alinanova.tidalwatch.ui.common

import dev.alinanova.tidalwatch.core.predict.validEnd
import dev.alinanova.tidalwatch.core.repo.LogRepository
import java.time.LocalDate

/**
 * Keeps the answer of a range sheet: the web app's `saveRange`. [oldStart] is the shark week being
 * edited, or null to add one. An end that does not fit its start is left out.
 */
suspend fun LogRepository.saveRange(oldStart: LocalDate?, answer: RangeAnswer) {
  when (answer) {
    is RangeAnswer.Save ->
        changeSharkWeek(oldStart, answer.days.start, validEnd(answer.days.start, answer.days.end))
    RangeAnswer.Remove -> oldStart?.let { removeSharkWeek(it) }
  }
}

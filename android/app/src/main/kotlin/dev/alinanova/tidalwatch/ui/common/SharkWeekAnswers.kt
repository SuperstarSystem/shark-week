package dev.alinanova.tidalwatch.ui.common

import dev.alinanova.tidalwatch.core.predict.validEnd
import dev.alinanova.tidalwatch.core.repo.LogRepository
import java.time.LocalDate

/**
 * The answer of an "Add an earlier one" sheet, the same on Home and History: the web app's
 * `addEarlier`, which asks for the next one until it is cancelled. [ask] opens the sheet of that
 * next `round`; it goes first, so that a second tap finds nothing to answer.
 */
fun Writes.addEarlier(
    logs: LogRepository,
    round: Int,
    answer: RangeAnswer,
    ask: (round: Int) -> Unit,
) {
  ask(round + 1)
  write { logs.saveRange(null, answer) }
}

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

package dev.alinanova.tidalwatch.ui.common

import dev.alinanova.tidalwatch.core.predict.validEnd
import dev.alinanova.tidalwatch.core.repo.LogRepository
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * How long after an "Add" the next sheet's "Add" does nothing. Long enough for the second of a
 * double tap, also a slow one, and too short to fill in that sheet's days.
 */
private val SETTLING = 1.seconds

/**
 * The answers of the "Add an earlier one" sheets, the same on Home and History: the web app's
 * `addEarlier`, which asks for the next one until it is cancelled.
 */
class EarlierAdds(private val time: TimeSource = TimeSource.Monotonic) {
  private var last: TimeMark? = null

  /**
   * Saves the answer of the sheet of `round`. [ask] opens the sheet of the next one; it goes first,
   * so that a second tap before the redraw finds nothing to answer. A second tap after it finds the
   * next sheet's "Add" in the same place, and would save days nobody gave, so that sheet's answer
   * counts only once it has stood for [SETTLING]. The first sheet's counts at once.
   */
  fun add(
      writes: Writes,
      logs: LogRepository,
      round: Int,
      answer: RangeAnswer,
      ask: (round: Int) -> Unit,
  ) {
    val before = last
    if (round > 0 && before != null && before.elapsedNow() < SETTLING) return
    last = time.markNow()
    ask(round + 1)
    writes.write { logs.saveRange(null, answer) }
  }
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

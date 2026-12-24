package dev.alinanova.tidalwatch.core.model

import java.time.LocalDate

/** What was logged for one day. [flow] is null when it was not logged. */
data class DayLog(
    val date: LocalDate,
    val flow: FlowLevel?,
    val symptoms: List<String>,
    val note: String,
) {
  val hasFlow: Boolean
    get() = flow != null && flow != FlowLevel.NONE

  /**
   * True when nothing at all is logged. Such a day is not kept. [FlowLevel.NONE] is something
   * logged, and so is a note of spaces.
   */
  val isEmpty: Boolean
    get() = flow == null && symptoms.isEmpty() && note.isEmpty()
}

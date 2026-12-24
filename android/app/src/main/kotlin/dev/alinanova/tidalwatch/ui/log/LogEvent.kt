package dev.alinanova.tidalwatch.ui.log

import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.ui.common.StartedQuestion
import java.time.LocalDate

/**
 * What the user does on Log. A change carries the day that was on the screen when it was made, so
 * that one made around midnight lands on the day that was shown.
 */
sealed interface LogEvent {
  data class DayPicked(val date: LocalDate) : LogEvent

  data class FlowTapped(val day: LocalDate, val level: FlowLevel) : LogEvent

  data class SymptomTapped(val day: LocalDate, val name: String) : LogEvent

  /** "Add", with what was typed under "Add your own". */
  data class SymptomAdded(val day: LocalDate, val text: String) : LogEvent

  /** The whole note, as it now stands. */
  data class NoteTyped(val day: LocalDate, val text: String) : LogEvent

  /** The note field or the app has been left: what is typed is saved at once. */
  data object NoteLeft : LogEvent

  /** "Yes, it started" with the day, or "Not yet" with none. */
  data class StartedAnswered(val question: StartedQuestion, val start: LocalDate?) : LogEvent

  /** The sheet was swiped away or gone back from: nothing is written. */
  data class SheetClosed(val question: StartedQuestion) : LogEvent
}

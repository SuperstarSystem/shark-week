package dev.alinanova.tidalwatch.ui.home

import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.ui.common.RangeAnswer
import java.time.LocalDate

/** What the user does on Home. A tap carries the day that was on the screen when it was made. */
sealed interface HomeEvent {
  data object StartTapped : HomeEvent

  data class EndTapped(val start: LocalDate) : HomeEvent

  /** "Log today" and "More…". The shell acts on it, not Home's view model. */
  data class LogTapped(val day: LocalDate) : HomeEvent

  data object AddEarlierTapped : HomeEvent

  /** "OK" under the sentence that the logs were set aside. */
  data object SetAsideOkTapped : HomeEvent

  /** "OK" under the sentence that the logs came back without the app lock. */
  data object NotRestoredOkTapped : HomeEvent

  data class CheckTapped(val day: LocalDate) : HomeEvent

  data class FlowTapped(val day: LocalDate, val level: FlowLevel) : HomeEvent

  data class SymptomTapped(val day: LocalDate, val name: String) : HomeEvent

  /**
   * Something done in [sheet]. It counts only while that sheet is open, so that a second quick tap
   * saves nothing.
   */
  sealed interface InSheet : HomeEvent {
    val sheet: HomeSheet
  }

  /** "Save" in the sheet for a start or an end. */
  data class DateSaved(override val sheet: HomeSheet, val date: LocalDate) : InSheet

  data class RangeSaved(override val sheet: HomeSheet.AddEarlier, val answer: RangeAnswer) : InSheet

  /** "Yes, it started" with the day, or "Not yet" with none. */
  data class StartedAnswered(override val sheet: HomeSheet.Started, val start: LocalDate?) : InSheet

  /** Cancelled, swiped away or gone back from: nothing is written. */
  data class SheetClosed(override val sheet: HomeSheet) : InSheet
}

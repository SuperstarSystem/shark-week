package dev.alinanova.tidalwatch.ui.history

import dev.alinanova.tidalwatch.ui.common.RangeAnswer
import java.time.LocalDate

/** What the user does on History. */
sealed interface HistoryEvent {
  data object PreviousMonthTapped : HistoryEvent

  data object NextMonthTapped : HistoryEvent

  /** A day of the grid. The shell acts on it, not History's view model: it opens Log. */
  data class DayTapped(val day: LocalDate) : HistoryEvent

  /** A row of the list, by the start of its shark week. */
  data class WeekTapped(val start: LocalDate) : HistoryEvent

  data object AddEarlierTapped : HistoryEvent

  /**
   * Something done in [sheet]. It counts only while that sheet is open, so that a second quick tap
   * saves nothing.
   */
  sealed interface InSheet : HistoryEvent {
    val sheet: HistorySheet
  }

  /** "Add" in the sheet for an earlier one. */
  data class RangeSaved(override val sheet: HistorySheet.AddEarlier, val answer: RangeAnswer) :
      InSheet

  /** "Save" or "Remove" in the sheet for a past one. */
  data class EditAnswered(override val sheet: HistorySheet.Edit, val answer: RangeAnswer) : InSheet

  /** Cancelled, swiped away or gone back from: nothing is written. */
  data class SheetClosed(override val sheet: HistorySheet) : InSheet
}

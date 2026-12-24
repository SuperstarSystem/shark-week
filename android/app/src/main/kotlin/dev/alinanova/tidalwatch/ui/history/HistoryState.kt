package dev.alinanova.tidalwatch.ui.history

import dev.alinanova.tidalwatch.core.model.FlowLevel
import dev.alinanova.tidalwatch.core.model.SharkWeek
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** What History shows. Values, not sentences: the screen has the words. */
data class HistoryState(
    val today: LocalDate,
    /** The month of the grid. */
    val month: YearMonth,
    /** The day the grid's weeks start on. */
    val firstDay: DayOfWeek,
    /** The empty cells before the 1st. */
    val blankDays: Int,
    /** Every day of [month], in order. */
    val days: List<MonthDay>,
    /** The past shark weeks, newest first. */
    val past: List<PastSharkWeek>,
    val sheet: HistorySheet?,
)

/** A day of the month and what marks it. */
data class MonthDay(
    val date: LocalDate,
    val sharkWeek: Boolean,
    /** The flow that gives the day its shade, spotting to heavy; "none" gives none. */
    val flow: FlowLevel?,
    /** Something is logged. */
    val logged: Boolean,
    val today: Boolean,
    /** The guess for the next start, when it is today or later. */
    val guess: Boolean,
    /** A day after today cannot be opened. */
    val tappable: Boolean,
)

/** A row of the list. */
data class PastSharkWeek(
    val start: LocalDate,
    val end: LocalDate?,
    /** How many days it lasted, both ends counted; null when no end is logged. */
    val length: Int?,
    /** The days from the start before this one; null for the first one logged. */
    val daysAfterPrevious: Int?,
)

/** The sheet that is open over History. */
sealed interface HistorySheet {
  /** [week] as it is stored. */
  data class Edit(val week: SharkWeek) : HistorySheet

  /** Each [round] is a fresh sheet: it opens again after each one added. */
  data class AddEarlier(val round: Int) : HistorySheet
}

/** Today, and the month History is on. */
internal data class ShownMonth(val today: LocalDate, val month: YearMonth)

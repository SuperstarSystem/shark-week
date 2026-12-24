package dev.alinanova.tidalwatch.ui.history

import dev.alinanova.tidalwatch.core.model.History
import java.time.LocalDate

/*
 * The open sheet is kept in saved state as a short string, its kind and what it is about, such as
 * "edit:2024-03-05". Nothing that is logged goes in it but the start of the shark week being edited.
 */

private const val EDIT = "edit"
private const val ADD = "add"

internal val HistorySheet.key: String
  get() =
      when (this) {
        is HistorySheet.Edit -> editKey(week.start)
        is HistorySheet.AddEarlier -> "$ADD:$round"
      }

internal fun editKey(start: LocalDate): String = "$EDIT:$start"

/** The sheet of [key]; null also when the shark week it was to edit is gone. */
internal fun sheetOf(key: String?, history: History): HistorySheet? {
  val about = key?.substringAfter(':').orEmpty()
  return when (key?.substringBefore(':')) {
    EDIT -> {
      val start = LocalDate.parse(about)
      history.sharkWeeks.find { it.start == start }?.let(HistorySheet::Edit)
    }
    ADD -> HistorySheet.AddEarlier(about.toInt())
    else -> null
  }
}

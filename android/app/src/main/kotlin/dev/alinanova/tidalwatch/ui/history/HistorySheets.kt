package dev.alinanova.tidalwatch.ui.history

import androidx.compose.runtime.Composable
import dev.alinanova.tidalwatch.ui.common.RangeSheet
import dev.alinanova.tidalwatch.ui.common.addRangeQuestion
import dev.alinanova.tidalwatch.ui.common.editRangeQuestion

/** The open sheet, if any. */
@Composable
internal fun HistorySheets(state: HistoryState, onEvent: (HistoryEvent) -> Unit) {
  val sheet = state.sheet ?: return
  val close = { onEvent(HistoryEvent.SheetClosed(sheet)) }
  when (sheet) {
    is HistorySheet.Edit ->
        RangeSheet(
            editRangeQuestion(sheet.week, state.today),
            { onEvent(HistoryEvent.EditAnswered(sheet, it)) },
            close,
        )
    is HistorySheet.AddEarlier ->
        RangeSheet(
            addRangeQuestion(state.today, sheet.round),
            { onEvent(HistoryEvent.RangeSaved(sheet, it)) },
            close,
        )
  }
}

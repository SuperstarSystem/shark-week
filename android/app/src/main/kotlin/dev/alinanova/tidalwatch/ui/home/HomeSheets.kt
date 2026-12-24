package dev.alinanova.tidalwatch.ui.home

import androidx.compose.runtime.Composable
import dev.alinanova.tidalwatch.ui.common.DateSheet
import dev.alinanova.tidalwatch.ui.common.RangeSheet
import dev.alinanova.tidalwatch.ui.common.StartedSheet
import dev.alinanova.tidalwatch.ui.common.addRangeQuestion
import dev.alinanova.tidalwatch.ui.common.endDateQuestion
import dev.alinanova.tidalwatch.ui.common.startDateQuestion
import java.time.LocalDate

/** The open sheet, if any. */
@Composable
internal fun HomeSheets(state: HomeState, onEvent: (HomeEvent) -> Unit) {
  val sheet = state.sheet ?: return
  val close = { onEvent(HomeEvent.SheetClosed(sheet)) }
  val save = { date: LocalDate -> onEvent(HomeEvent.DateSaved(sheet, date)) }
  when (sheet) {
    HomeSheet.Start -> DateSheet(startDateQuestion(state.today), save, close)
    is HomeSheet.End -> DateSheet(endDateQuestion(state.today, sheet.start), save, close)
    is HomeSheet.AddEarlier ->
        RangeSheet(
            addRangeQuestion(state.today, sheet.round),
            { onEvent(HomeEvent.RangeSaved(sheet, it)) },
            close,
        )
    is HomeSheet.Started ->
        StartedSheet(
            sheet.question,
            state.today,
            { onEvent(HomeEvent.StartedAnswered(sheet, it)) },
            close,
        )
  }
}

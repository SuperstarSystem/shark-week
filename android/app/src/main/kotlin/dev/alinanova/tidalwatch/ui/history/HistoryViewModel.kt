package dev.alinanova.tidalwatch.ui.history

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.ui.common.EarlierAdds
import dev.alinanova.tidalwatch.ui.common.KEEP_MILLIS
import dev.alinanova.tidalwatch.ui.common.Writes
import dev.alinanova.tidalwatch.ui.common.readOrNull
import dev.alinanova.tidalwatch.ui.common.saveRange
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

/** The month shown, such as "2024-03". */
private const val MONTH = "history.month"

private const val SHEET = "history.sheet"

class HistoryViewModel(
    private val logs: LogRepository,
    today: Flow<LocalDate>,
    private val writes: Writes,
    private val saved: SavedStateHandle,
    time: TimeSource = TimeSource.Monotonic,
) : ViewModel() {
  private val earlier = EarlierAdds(time)

  private val sheetKey: StateFlow<String?> = saved.getStateFlow(SHEET, null)

  private val shown =
      combine(today, saved.getStateFlow<String?>(MONTH, null)) { now, kept ->
        // The current month the first time. From then on it stays, also when the month turns.
        val month =
            kept?.let(YearMonth::parse) ?: YearMonth.from(now).also { saved[MONTH] = it.toString() }
        ShownMonth(now, month)
      }

  /** The screen's to say, with [weekStartsOn]: it follows the phone, which this outlives. */
  private val firstDay = MutableStateFlow<DayOfWeek?>(null)

  /** Null until the repository has answered and [weekStartsOn] was called. */
  val state: StateFlow<HistoryState?> =
      combine(logs.history, shown, sheetKey, firstDay.filterNotNull(), ::historyState)
          .onEach { if (it.sheet == null) closeStaleSheet() }
          .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), null)

  fun weekStartsOn(day: DayOfWeek) {
    firstDay.value = day
  }

  fun onEvent(event: HistoryEvent) {
    when (event) {
      HistoryEvent.PreviousMonthTapped -> turn(-1)
      HistoryEvent.NextMonthTapped -> turn(1)
      is HistoryEvent.WeekTapped -> open(editKey(event.start))
      HistoryEvent.AddEarlierTapped -> open(HistorySheet.AddEarlier(0).key)
      is HistoryEvent.InSheet -> if (event.sheet.key == sheetKey.value) inSheet(event)
      // The shell's to act on.
      is HistoryEvent.DayTapped -> Unit
    }
  }

  private fun turn(months: Long) {
    val month = saved.get<String>(MONTH) ?: return
    saved[MONTH] = YearMonth.parse(month).plusMonths(months).toString()
  }

  private fun open(key: String?) {
    saved[SHEET] = key
  }

  /** Closes the open sheet first, then saves, so that a second tap finds nothing to answer. */
  private fun inSheet(event: HistoryEvent.InSheet) {
    when (event) {
      is HistoryEvent.RangeSaved ->
          earlier.add(writes, logs, event.sheet.round, event.answer) {
            open(HistorySheet.AddEarlier(it).key)
          }
      is HistoryEvent.EditAnswered -> {
        open(null)
        writes.write { logs.saveRange(event.sheet.week.start, event.answer) }
      }
      is HistoryEvent.SheetClosed -> open(null)
    }
  }

  /** Forgets an edit of a shark week that is gone, so that the sheet does not come back. */
  private suspend fun closeStaleSheet() {
    val key = sheetKey.value ?: return
    val history = logs.readOrNull() ?: return
    if (sheetOf(key, history) == null && sheetKey.value == key) open(null)
  }
}

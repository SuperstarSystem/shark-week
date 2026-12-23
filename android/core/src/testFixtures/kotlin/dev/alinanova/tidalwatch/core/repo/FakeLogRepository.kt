package dev.alinanova.tidalwatch.core.repo

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.model.SharkWeek
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** A [LogRepository] that keeps everything in memory, starting with [initial]. */
class FakeLogRepository(initial: History = History()) : LogRepository {
  private val state = MutableStateFlow(initial)

  override val history: Flow<History> = state.asStateFlow()

  override suspend fun saveDay(log: DayLog) {
    if (log.isEmpty) clearDay(log.date) else change(logs = { it + (log.date to log) })
  }

  override suspend fun clearDay(date: LocalDate) = change(logs = { it - date })

  override suspend fun addStart(date: LocalDate) = change { weeks ->
    if (weeks.any { it.start == date }) weeks else weeks + SharkWeek(date, null)
  }

  override suspend fun setEnd(start: LocalDate, end: LocalDate?) = change { weeks ->
    weeks.map { if (it.start == start) SharkWeek(start, end) else it }
  }

  override suspend fun changeSharkWeek(
      oldStart: LocalDate?,
      newStart: LocalDate,
      end: LocalDate?,
  ) = change { weeks ->
    weeks.filterNot { it.start == oldStart || it.start == newStart } + SharkWeek(newStart, end)
  }

  override suspend fun removeSharkWeek(start: LocalDate) = change { weeks ->
    weeks.filterNot { it.start == start }
  }

  override suspend fun markNotStart(dates: Collection<LocalDate>) =
      change(notStart = { it + dates })

  override suspend fun replaceAll(history: History) {
    state.value = history
  }

  override suspend fun deleteEverything() = replaceAll(History())

  /** Changes the parts that are named and keeps the others. */
  private fun change(
      logs: (Map<LocalDate, DayLog>) -> Map<LocalDate, DayLog> = { it },
      notStart: (Set<LocalDate>) -> Set<LocalDate> = { it },
      sharkWeeks: (List<SharkWeek>) -> List<SharkWeek> = { it },
  ) = state.update { History(sharkWeeks(it.sharkWeeks), logs(it.logs), notStart(it.notStart)) }
}

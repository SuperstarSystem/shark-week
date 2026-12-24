package dev.alinanova.tidalwatch.ui.common

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.model.History
import dev.alinanova.tidalwatch.core.repo.FakeLogRepository
import dev.alinanova.tidalwatch.core.repo.LogRepository
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

/** Logs whose saves of days and whose reads can be made to fail. */
internal class FailingLogs(private val inner: LogRepository = FakeLogRepository()) :
    LogRepository by inner {
  var failSaves = false
  var failReads = false

  /** While true, collecting [history] fails. */
  val broken = MutableStateFlow(false)

  override val history: Flow<History> =
      combine(inner.history, broken) { history, fails ->
        if (fails) throw IOException("made up")
        history
      }

  override suspend fun read(): History {
    if (failReads) throw IOException("made up")
    return inner.read()
  }

  override suspend fun updateDay(date: LocalDate, change: (DayLog?) -> DayLog?) {
    if (failSaves) throw IOException("made up")
    inner.updateDay(date, change)
  }
}

package dev.alinanova.tidalwatch.ui.common

import dev.alinanova.tidalwatch.core.model.DayLog
import dev.alinanova.tidalwatch.core.repo.LogRepository
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

/** Saves that take a second each, so that they are still going when the next one is asked for. */
internal class SlowLogs(private val inner: LogRepository) : LogRepository by inner {
  override suspend fun saveDay(log: DayLog) {
    delay(1.seconds)
    inner.saveDay(log)
  }

  override suspend fun updateDay(date: LocalDate, change: (DayLog?) -> DayLog?) {
    delay(1.seconds)
    inner.updateDay(date, change)
  }
}

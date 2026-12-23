package dev.alinanova.tidalwatch.di

import android.content.Context
import androidx.lifecycle.ProcessLifecycleOwner
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import dev.alinanova.tidalwatch.data.DataStoreSettingsRepository
import dev.alinanova.tidalwatch.data.RoomLogRepository
import dev.alinanova.tidalwatch.data.appDatabase
import dev.alinanova.tidalwatch.data.settingsStore
import dev.alinanova.tidalwatch.ui.common.Splashes
import dev.alinanova.tidalwatch.ui.common.Writes
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.job

/**
 * What the app is made of, each built once. Make one for each process: the settings file takes only
 * one store at a time. Building it touches no file; the database and the settings file are opened
 * when they are first used, so that the app can start without waiting for the disk.
 */
class AppContainer(context: Context) {
  /** The settings store and the saves work in this. It lasts as long as the process. */
  private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
  private val database = appDatabase(context)

  val logs: LogRepository = RoomLogRepository(database)
  val settings: SettingsRepository = DataStoreSettingsRepository(settingsStore(context, scope))

  /** See [todayFlow]. */
  val today: Flow<LocalDate> =
      todayFlow(ZonedDateTime::now, ProcessLifecycleOwner.get().lifecycle.toFront())

  val writes = Writes(scope)
  val splashes = Splashes()

  /**
   * Frees both files. The app never calls it, as the end of the process does that. It is for tests,
   * which outlive the app they start.
   */
  internal suspend fun close() {
    scope.cancel()
    scope.coroutineContext.job.join()
    database.close()
  }
}

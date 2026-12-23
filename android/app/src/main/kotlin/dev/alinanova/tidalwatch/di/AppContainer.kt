package dev.alinanova.tidalwatch.di

import android.content.Context
import android.content.pm.PackageManager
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
  private val app = context.applicationContext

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

  /** The installed app's version name. */
  val versionName: String by lazy {
    app.packageManager
        .getPackageInfo(app.packageName, PackageManager.PackageInfoFlags.of(0))
        .versionName
        .orEmpty()
  }

  private val deletion = Deletion(writes, listOf(logs::deleteEverything, settings::reset))

  /**
   * Adds [step] to what "Delete everything" does, after the logs and the settings. Whatever else is
   * kept on the phone is added here. A step that fails throws.
   */
  fun onDeleteEverything(step: suspend () -> Unit) = deletion.add(step)

  /** See [Deletion]. True when everything was deleted. */
  suspend fun deleteEverything(): Boolean = deletion.run()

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

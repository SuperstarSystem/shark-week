package dev.alinanova.tidalwatch

import android.app.Application
import androidx.work.Configuration
import dev.alinanova.tidalwatch.di.AppContainer

/** The app's process. It owns the one [AppContainer]; screens get what they need from it. */
class TidalWatchApp : Application(), Configuration.Provider {
  /** Only a test puts another one here, after closing this one. */
  lateinit var container: AppContainer
    internal set

  /**
   * WorkManager starts from this when the app first asks for it. It is told to write nothing to the
   * system log: the level is above that of every line its logger writes. Not `Log.ASSERT`, as only
   * SafeLog may name `Log`.
   */
  override val workManagerConfiguration: Configuration
    get() = Configuration.Builder().setMinimumLoggingLevel(Int.MAX_VALUE).build()

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
    // Opens no file: it only waits for the app to come to the front.
    container.followTheFront()
    // Android keeps the channels itself, so this opens no file of the app's.
    container.reminders.notifier.createChannels()
  }
}

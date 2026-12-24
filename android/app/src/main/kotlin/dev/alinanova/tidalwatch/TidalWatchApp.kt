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
   * WorkManager starts from this when the app first asks for it. The level asks it to write nothing
   * to the system log. Version 2.12.0 does not listen, so the shrunk builds drop its lines by a
   * rule in src/main/keepRules; the debug build still writes them, and they hold nothing of the
   * user's. See "The reminder job" in android/CONSTRAINTS.md. Not `Log.ASSERT`, as only SafeLog may
   * name `Log`.
   */
  override val workManagerConfiguration: Configuration
    get() = Configuration.Builder().setMinimumLoggingLevel(Int.MAX_VALUE).build()

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
    // Opens no file: it only waits for the app to come to the front.
    container.followTheFront()
    // Nor does this: it waits for the app to leave the screen.
    container.followTheBack()
    // Android keeps the channels itself, so this opens no file of the app's.
    container.reminders.notifier.createChannels()
  }
}

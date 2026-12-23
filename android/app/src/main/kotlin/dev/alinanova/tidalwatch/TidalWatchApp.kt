package dev.alinanova.tidalwatch

import android.app.Application
import dev.alinanova.tidalwatch.di.AppContainer

/** The app's process. It owns the one [AppContainer]; screens get what they need from it. */
class TidalWatchApp : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
    // Opens no file: it only waits for the app to come to the front.
    container.followTheFront()
  }
}

package dev.alinanova.tidalwatch.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The database to use now, and whether one that was used has been given up. */
internal interface CurrentDatabase {
  val current: StateFlow<AppDatabase>

  /**
   * True when [database] was found damaged and another is [current]. Ask after a call on it has
   * failed: while it is being set aside this waits, as other calls on it fail from the moment it is
   * closed.
   */
  fun isReplaced(database: AppDatabase): Boolean = current.value !== database
}

/**
 * The database of the logs as the app runs. When one is found damaged it is set aside and a new one
 * is built in its place, both under one lock. The old one is closed in [scope]: Room's `close` can
 * wait for work of its own, which may be what met the damage.
 */
internal class LogDatabase(
    private val context: Context,
    private val aside: SetAside,
    private val scope: CoroutineScope,
) : CurrentDatabase {
  private val state = MutableStateFlow(build())

  override val current: StateFlow<AppDatabase> = state.asStateFlow()

  @Synchronized override fun isReplaced(database: AppDatabase): Boolean = state.value !== database

  private fun build(): AppDatabase {
    lateinit var database: AppDatabase
    database =
        appDatabase(context, SetAsideDriver(aside) { setAside -> replace(database, setAside) })
    return database
  }

  @Synchronized
  private fun replace(damaged: AppDatabase, setAside: () -> Unit) {
    try {
      setAside()
    } finally {
      // Also when the files could not be moved: the next open tries again.
      if (state.value === damaged) {
        state.value = build()
        scope.launch { damaged.close() }
      }
    }
  }

  fun close() = state.value.close()
}

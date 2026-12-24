package dev.alinanova.tidalwatch.backup

import dev.alinanova.tidalwatch.core.backup.BackupData
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import kotlinx.coroutines.flow.first

/**
 * The two stores that a backup is made of. [logsSetAside] says whether the logs were found damaged
 * and the user is still to be told.
 */
internal class UserData(
    val logs: LogRepository,
    val settings: SettingsRepository,
    private val logsSetAside: () -> Boolean = { false },
) {
  /** What they hold now. Call it in the queue of saves, so that earlier saves are in it. */
  suspend fun read() = BackupData(logs.history.first(), settings.settings.first())

  /**
   * As [read], but null when this very read finds the logs damaged: what it then gives is the empty
   * history that took their place, which the user did not ask to save.
   */
  suspend fun readToSave(): BackupData? {
    val before = logsSetAside()
    return read().takeIf { before || !logsSetAside() }
  }
}

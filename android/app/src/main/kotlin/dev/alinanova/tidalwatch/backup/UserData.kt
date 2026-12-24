package dev.alinanova.tidalwatch.backup

import dev.alinanova.tidalwatch.core.backup.BackupData
import dev.alinanova.tidalwatch.core.repo.LogRepository
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import kotlinx.coroutines.flow.first

/** The two stores that a backup is made of. */
internal class UserData(val logs: LogRepository, val settings: SettingsRepository) {
  /** What they hold now. Call it in the queue of saves, so that earlier saves are in it. */
  suspend fun read() = BackupData(logs.history.first(), settings.settings.first())
}

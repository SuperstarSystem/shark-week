package dev.alinanova.tidalwatch.core.repo

import dev.alinanova.tidalwatch.core.model.Settings
import kotlinx.coroutines.flow.Flow

/**
 * The settings that go in a backup, the user's own symptoms and gear among them. A change is kept
 * by the time its function returns, and [settings] then emits the new state. A call that changes
 * nothing need not emit. A call that is cancelled may still have kept its change.
 */
interface SettingsRepository {
  /** The settings: the current ones when collection begins, then again after each change. */
  val settings: Flow<Settings>

  /**
   * Keeps what [change] makes of the current settings, with no other change between reading them
   * and keeping the result. [change] must only compute: it may be called more than once. If it
   * throws, nothing changes.
   */
  suspend fun update(change: (Settings) -> Settings)

  /** Replaces all settings with [settings]. */
  suspend fun replaceAll(settings: Settings)

  /** Puts every setting back to its default, `Settings()`. */
  suspend fun reset()
}

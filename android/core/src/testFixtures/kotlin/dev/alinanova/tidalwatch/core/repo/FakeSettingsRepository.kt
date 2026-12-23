package dev.alinanova.tidalwatch.core.repo

import dev.alinanova.tidalwatch.core.model.Settings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** A [SettingsRepository] that keeps the settings in memory, starting with [initial]. */
class FakeSettingsRepository(initial: Settings = Settings()) : SettingsRepository {
  private val state = MutableStateFlow(initial)

  override val settings: Flow<Settings> = state.asStateFlow()

  override suspend fun update(change: (Settings) -> Settings) = state.update(change)

  override suspend fun replaceAll(settings: Settings) {
    state.value = settings
  }

  override suspend fun reset() = replaceAll(Settings())
}

package dev.alinanova.tidalwatch.data

import androidx.datastore.core.DataStore
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import kotlinx.coroutines.flow.Flow

/** The settings in a file, through [store]. Each change is one step of the store. */
internal class DataStoreSettingsRepository(private val store: DataStore<Settings>) :
    SettingsRepository {
  override val settings: Flow<Settings> = store.data

  override suspend fun update(change: (Settings) -> Settings) {
    store.updateData { change(it) }
  }

  override suspend fun replaceAll(settings: Settings) = update { settings }

  override suspend fun reset() = replaceAll(Settings())
}

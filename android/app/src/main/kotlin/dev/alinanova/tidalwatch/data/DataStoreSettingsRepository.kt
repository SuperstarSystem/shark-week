package dev.alinanova.tidalwatch.data

import androidx.datastore.core.DataStore
import dev.alinanova.tidalwatch.core.model.Settings
import dev.alinanova.tidalwatch.core.repo.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The settings in a file, through [store]. Each change is one step of the store. */
internal class DataStoreSettingsRepository(private val store: DataStore<StoredSettings>) :
    SettingsRepository {
  override val settings: Flow<Settings> = store.data.map { it.settings }.distinctUntilChanged()

  override suspend fun update(change: (Settings) -> Settings) {
    store.updateData { it.copy(settings = change(it.settings)) }
  }

  override suspend fun replaceAll(settings: Settings) = update { settings }

  /** Writes the file even when the defaults are what it reads as ([StoredSettings]). */
  override suspend fun reset() {
    store.updateData { StoredSettings(Settings(), it.rewrite + 1) }
  }
}

package dev.alinanova.tidalwatch.core.repo

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** An [ApiKeyStore] and [ApiKeyReader] that keeps the key in memory. It starts without one. */
class FakeApiKeyStore : ApiKeyStore, ApiKeyReader {
  private val key = MutableStateFlow<String?>(null)

  override val hasKey: Flow<Boolean> = key.map { it != null }.distinctUntilChanged()

  override suspend fun save(text: String) {
    require(text.isNotBlank()) { "The key is blank" }
    key.value = text
  }

  override suspend fun remove() {
    key.value = null
  }

  override suspend fun read(): String? = key.value

  /** Says nothing of the key, so that printing the store cannot give it away. */
  override fun toString() = "FakeApiKeyStore"
}

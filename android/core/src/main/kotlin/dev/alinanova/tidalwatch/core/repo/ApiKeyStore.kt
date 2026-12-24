package dev.alinanova.tidalwatch.core.repo

import kotlinx.coroutines.flow.Flow

/**
 * The user's own Anthropic key, as screens see it: they can save it and remove it, and learn
 * whether there is one, but never read it back. A change is kept by the time its function returns,
 * and [hasKey] then emits the new state. A call that changes nothing need not emit. A call that is
 * cancelled may still have kept its change.
 *
 * The key is never shown again, and must never be put in a log, an exception or a state object. It
 * is in no backup.
 */
interface ApiKeyStore {
  /**
   * Whether a key is saved: the answer when collection begins, then again after each change. A key
   * that cannot be read any more counts as no key.
   */
  val hasKey: Flow<Boolean>

  /**
   * Keeps [text] as the key, in place of any other. [text] must not be blank: that throws an
   * IllegalArgumentException, whose message does not contain it, and changes nothing.
   */
  suspend fun save(text: String)

  /** Removes the key. With no key, does nothing. */
  suspend fun remove()
}

/** Reads the key back, for the request that needs it. Screens are never given this. */
interface ApiKeyReader {
  /**
   * The key, or null when there is none or it cannot be read any more. It must never be put in a
   * log, an exception or a state object.
   */
  suspend fun read(): String?
}

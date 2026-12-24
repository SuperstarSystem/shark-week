package dev.alinanova.tidalwatch.keys

import javax.crypto.SecretKey

/**
 * The HMAC key that the slow hash of the PIN is keyed with. An interface so that unit tests can
 * give a software key, as with [SecretKeys].
 */
internal interface PinKeys {
  /** The key, or null when there is none. A key that is there but cannot be loaded throws. */
  fun get(): SecretKey?

  /** Makes a new key, in place of any other. */
  fun create(): SecretKey

  /** Removes the key. With no key, does nothing. A failure throws. */
  fun delete()
}

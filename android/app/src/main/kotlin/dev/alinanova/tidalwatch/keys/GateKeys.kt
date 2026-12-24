package dev.alinanova.tidalwatch.keys

import javax.crypto.SecretKey

/**
 * The key that can be used only just after a fingerprint, a face or the screen lock, which proves
 * that the prompt's answer is real. An interface for unit tests, as [PinKeys] is.
 */
internal interface GateKeys {
  /** The key, or null when there is none. A key that is there but cannot be loaded throws. */
  fun get(): SecretKey?

  /** Makes a new key, in place of any other. The phone must have a screen lock. */
  fun create(): SecretKey

  /** Removes the key. With no key, does nothing. A failure throws. */
  fun delete()
}

package dev.alinanova.tidalwatch.keys

import javax.crypto.SecretKey

/**
 * The one secret key that the saved Anthropic key is encrypted with. An interface so that unit
 * tests can give a software key: the Android Keystore is not there under Robolectric.
 */
internal interface SecretKeys {
  /** The key, or null when there is none or it cannot be loaded any more. */
  fun get(): SecretKey?

  /** Makes a new key, in place of any other. */
  fun create(): SecretKey

  /** Removes the key. With no key, does nothing. A failure throws. */
  fun delete()
}

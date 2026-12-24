package dev.alinanova.tidalwatch.keys

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

private const val PROVIDER = "AndroidKeyStore"
private const val ALIAS = "tidalwatch.anthropic-api-key"
private const val KEY_BITS = 256

/**
 * An AES key that lives in the Android Keystore, which never hands out the key itself. It asks for
 * no user authentication: whether the app locks is decided elsewhere.
 */
internal class KeystoreSecretKeys : SecretKeys {
  override fun get(): SecretKey? =
      try {
        keyStore().getKey(ALIAS, null) as? SecretKey
      } catch (_: GeneralSecurityException) {
        // UnrecoverableKeyException and its kin: a key that cannot be loaded is no key.
        null
      } catch (_: ProviderException) {
        null
      }

  /** Generating under an alias that is taken replaces what was there. */
  override fun create(): SecretKey {
    val purposes = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
    val spec =
        KeyGenParameterSpec.Builder(ALIAS, purposes)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_BITS)
            .build()
    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
    generator.init(spec)
    return generator.generateKey()
  }

  override fun delete() = keyStore().deleteEntry(ALIAS)

  override fun toString() = "KeystoreSecretKeys"

  private fun keyStore(): KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
}

package dev.alinanova.tidalwatch.keys

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

private const val PROVIDER = "AndroidKeyStore"

/**
 * One HMAC-SHA-256 key in the Android Keystore, which never hands out the key itself. [restrict]
 * says what, if anything, is needed before it can be used.
 */
internal open class KeystoreHmacKey(
    private val alias: String,
    private val restrict: KeyGenParameterSpec.Builder.() -> Unit = {},
) {
  fun get(): SecretKey? = keyStore().getKey(alias, null) as? SecretKey

  /** Generating under an alias that is taken replaces what was there. */
  fun create(): SecretKey {
    val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN).apply(restrict)
    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, PROVIDER)
    generator.init(spec.build())
    return generator.generateKey()
  }

  fun delete() = keyStore().deleteEntry(alias)

  private fun keyStore(): KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
}

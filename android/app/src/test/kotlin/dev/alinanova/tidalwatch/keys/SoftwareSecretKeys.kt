package dev.alinanova.tidalwatch.keys

import android.security.keystore.KeyPermanentlyInvalidatedException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** An AES key in memory, standing in for the Keystore, with the ways that one can fail. */
internal class SoftwareSecretKeys : SecretKeys {
  private var key: SecretKey? = null
  var created = 0
    private set

  var deleted = 0
    private set

  var createFailure: Exception? = null
  var deleteFailure: Exception? = null

  override fun get() = key

  override fun create(): SecretKey {
    createFailure?.let { throw it }
    val generator = KeyGenerator.getInstance("AES")
    generator.init(256)
    created++
    return generator.generateKey().also { key = it }
  }

  override fun delete() {
    deleted++
    deleteFailure?.let { throw it }
    key = null
  }

  /** As a phone that was restored or cleared: the key is simply gone. */
  fun lose() {
    key = null
  }

  /** The key is still there, and every use of it says that it is invalidated. */
  fun invalidate() {
    key = InvalidatedKey()
  }

  private class InvalidatedKey : SecretKey {
    override fun getAlgorithm() = "AES"

    override fun getFormat() = "RAW"

    override fun getEncoded(): ByteArray = throw KeyPermanentlyInvalidatedException()
  }
}

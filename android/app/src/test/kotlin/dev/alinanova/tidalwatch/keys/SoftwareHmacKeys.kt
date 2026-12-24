package dev.alinanova.tidalwatch.keys

import android.security.keystore.KeyPermanentlyInvalidatedException
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

private const val KEY_BYTES = 32

/** An HMAC key in memory, standing in for the Keystore, with the ways that one can fail. */
internal open class SoftwareHmacKeys {
  private var key: SecretKey? = null
  var created = 0
    private set

  var deleted = 0
    private set

  var getFailure: Exception? = null
  var createFailure: Exception? = null
  var deleteFailure: Exception? = null

  /** What a new key is, when it is not to be a working one. */
  var makes: (() -> SecretKey)? = null

  fun get(): SecretKey? {
    getFailure?.let { throw it }
    return key
  }

  fun create(): SecretKey {
    createFailure?.let { throw it }
    created++
    val bytes = ByteArray(KEY_BYTES).also { java.security.SecureRandom().nextBytes(it) }
    return (makes?.invoke() ?: SecretKeySpec(bytes, "HmacSHA256")).also { key = it }
  }

  fun delete() {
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
}

/** A key that the Keystore has made invalid for good. */
internal class InvalidatedKey : SecretKey {
  override fun getAlgorithm() = "HmacSHA256"

  override fun getFormat() = "RAW"

  override fun getEncoded(): ByteArray = throw KeyPermanentlyInvalidatedException()
}

internal class SoftwarePinKeys : SoftwareHmacKeys(), PinKeys

internal class SoftwareGateKeys : SoftwareHmacKeys(), GateKeys

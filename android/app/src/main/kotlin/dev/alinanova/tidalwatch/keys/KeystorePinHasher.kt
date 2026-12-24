package dev.alinanova.tidalwatch.keys

import dev.alinanova.tidalwatch.core.lock.PinAnswer
import dev.alinanova.tidalwatch.core.lock.PinHasher
import dev.alinanova.tidalwatch.core.lock.PinRecord
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.ProviderException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The count OWASP gives for PBKDF2 with HMAC-SHA-256. It is stored, so that it can be raised. */
private const val PIN_ROUNDS = 600_000
private const val SALT_BYTES = 16
private const val HASH_BITS = 256

/** Keyed with the hash, so that bytes made for another use are not taken for a PIN's. */
private val PURPOSE = "tidalwatch:app-lock-pin".encodeToByteArray()

/**
 * A salted slow hash of the PIN, keyed with a key of the phone, so that a copy of the lock's file
 * cannot be used to guess the PIN elsewhere. A failure is an answer, never a throw.
 */
internal class KeystorePinHasher(
    private val keys: PinKeys,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val rounds: Int = PIN_ROUNDS,
) : PinHasher {
  private val random by lazy { SecureRandom() }

  override suspend fun make(pin: String): PinRecord? = guarded {
    val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
    val hash = keyed(keys.get() ?: keys.create(), slowHash(pin, salt, rounds))
    val base64 = Base64.getEncoder()
    PinRecord(base64.encodeToString(salt), rounds, base64.encodeToString(hash))
  }

  /** A key that is gone is not made anew: it could only ever say that the PIN is wrong. */
  override suspend fun check(pin: String, record: PinRecord): PinAnswer =
      guarded {
        keys.get()?.let { key ->
          val base64 = Base64.getDecoder()
          val hash = slowHash(pin, base64.decode(record.salt), record.rounds)
          // Takes the same time wherever the two first differ.
          val same = MessageDigest.isEqual(keyed(key, hash), base64.decode(record.keyedHash))
          if (same) PinAnswer.RIGHT else PinAnswer.WRONG
        }
      } ?: PinAnswer.NOT_CHECKED

  override suspend fun delete() = withContext(dispatcher) { keys.delete() }

  override fun toString() = "KeystorePinHasher"

  /** Null when [block] failed. The exceptions are dropped on purpose: there is no log. */
  private suspend fun <R> guarded(block: () -> R): R? =
      withContext(dispatcher) {
        try {
          block()
        } catch (_: GeneralSecurityException) {
          null
        } catch (_: ProviderException) {
          null
        } catch (_: IllegalArgumentException) {
          // Text that is not Base64, an empty salt or no rounds.
          null
        }
      }

  private fun slowHash(pin: String, salt: ByteArray, count: Int): ByteArray {
    val spec = PBEKeySpec(pin.toCharArray(), salt, count, HASH_BITS)
    return try {
      SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    } finally {
      spec.clearPassword()
    }
  }

  private fun keyed(key: SecretKey, hash: ByteArray): ByteArray =
      Mac.getInstance("HmacSHA256").run {
        init(key)
        update(PURPOSE)
        doFinal(hash)
      }
}

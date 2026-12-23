package dev.alinanova.tidalwatch.keys

import android.content.Context
import dev.alinanova.tidalwatch.core.repo.ApiKeyReader
import dev.alinanova.tidalwatch.core.repo.ApiKeyStore
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.GeneralSecurityException
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal const val KEY_FILE_NAME = "anthropic-api-key"
internal const val KEY_TEMPORARY_FILE_NAME = "$KEY_FILE_NAME.new"

/** The file is this byte, the IV, and then the ciphertext with its tag. */
private const val VERSION: Byte = 1
private const val IV_BYTES = 12
private const val TAG_BITS = 128
private const val HEADER_BYTES = 1 + IV_BYTES
private const val TRANSFORMATION = "AES/GCM/NoPadding"

/**
 * Authenticated with the ciphertext, so bytes encrypted for another use are not taken for a key.
 */
private val PURPOSE = "tidalwatch:anthropic-api-key".encodeToByteArray()

/**
 * The user's Anthropic key, encrypted with a key from [secretKeys], in one file in the no-backup
 * folder, which Android leaves out of backups and device transfers. Nothing is opened until the
 * store is first used. [replace] moves the newly written file over the old one in one step.
 */
internal class EncryptedApiKeyStore(
    context: Context,
    private val secretKeys: SecretKeys,
    private val dispatcher: CoroutineDispatcher,
    private val replace: (from: File, to: File) -> Unit = ::replaceAtomically,
) : ApiKeyStore, ApiKeyReader {
  private val app = context.applicationContext
  private val file by lazy { File(app.noBackupFilesDir, KEY_FILE_NAME) }
  private val temporary by lazy { File(app.noBackupFilesDir, KEY_TEMPORARY_FILE_NAME) }
  private val mutex = Mutex()
  private val changes = MutableStateFlow(0)

  override val hasKey: Flow<Boolean> = changes.map { read() != null }.distinctUntilChanged()

  override suspend fun read(): String? = locked { decrypt() }

  override suspend fun save(text: String) {
    require(text.isNotBlank()) { "The key is blank" }
    changing { write(encrypt(text.encodeToByteArray())) }
  }

  override suspend fun remove() = changing {
    // All are tried even when one fails, and any failure is reported.
    val steps =
        listOf(
            { Files.deleteIfExists(temporary.toPath()) },
            { Files.deleteIfExists(file.toPath()) },
            { secretKeys.delete() },
        )
    val failures = steps.mapNotNull { runCatching(it).exceptionOrNull() }
    failures.firstOrNull()?.let { first ->
      failures.drop(1).forEach(first::addSuppressed)
      throw first
    }
  }

  override fun toString() = "EncryptedApiKeyStore"

  /** The lock is let go on [dispatcher] too: a caller whose own thread is busy holds up nobody. */
  private suspend fun <R> locked(block: () -> R): R =
      withContext(dispatcher) {
        mutex.withLock { block() }
      }

  /** [hasKey] looks again afterwards, also when the change failed or the caller was cancelled. */
  private suspend fun changing(change: () -> Unit) = locked {
    try {
      change()
    } finally {
      changes.update { it + 1 }
    }
  }

  private fun decrypt(): String? =
      try {
        val bytes = file.readBytes()
        val secretKey =
            if (bytes.size > HEADER_BYTES && bytes[0] == VERSION) secretKeys.get() else null
        secretKey?.let {
          val cipher = Cipher.getInstance(TRANSFORMATION)
          cipher.init(Cipher.DECRYPT_MODE, it, GCMParameterSpec(TAG_BITS, bytes, 1, IV_BYTES))
          cipher.updateAAD(PURPOSE)
          cipher.doFinal(bytes, HEADER_BYTES, bytes.size - HEADER_BYTES).decodeToString()
        }
      } catch (_: IOException) {
        null
      } catch (_: GeneralSecurityException) {
        // A changed or cut-short file, or a secret key that has been invalidated.
        null
      } catch (_: ProviderException) {
        null
      }

  /** A secret key that is gone or no longer works is made anew, once. */
  private fun encrypt(plain: ByteArray): ByteArray {
    val kept =
        secretKeys.get()?.let {
          try {
            seal(it, plain)
          } catch (_: GeneralSecurityException) {
            null
          } catch (_: ProviderException) {
            null
          }
        }
    return kept ?: seal(secretKeys.create(), plain)
  }

  /** The IV is the cipher's own, new each time. */
  private fun seal(secretKey: SecretKey, plain: ByteArray): ByteArray {
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, secretKey)
    cipher.updateAAD(PURPOSE)
    val sealed = cipher.doFinal(plain)
    check(cipher.iv.size == IV_BYTES) { "Unexpected IV length" }
    return byteArrayOf(VERSION) + cipher.iv + sealed
  }

  /** Written beside the file and then moved over it: a cut-short save leaves the old key. */
  private fun write(bytes: ByteArray) {
    try {
      FileOutputStream(temporary).use {
        it.write(bytes)
        it.fd.sync()
      }
      replace(temporary, file)
    } finally {
      temporary.delete()
    }
  }
}

private fun replaceAtomically(from: File, to: File) {
  Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE)
}

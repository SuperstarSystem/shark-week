package dev.alinanova.tidalwatch.keys

import android.security.keystore.KeyPermanentlyInvalidatedException
import dev.alinanova.tidalwatch.core.lock.BiometricGate
import dev.alinanova.tidalwatch.core.lock.GateAnswer
import java.security.GeneralSecurityException
import java.security.ProviderException
import javax.crypto.Mac
import javax.crypto.SecretKey
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the unlocked key is used on. The result is not needed, only that it can be made. */
private val PROOF = "tidalwatch:app-lock-gate".encodeToByteArray()

/**
 * Fingerprint or face, proven by a key that needs them. The prompt's word alone is not taken. A
 * phone with no screen lock is told apart, and a key that a removed screen lock made invalid is
 * made anew, once. Any other failure proves nothing.
 */
internal class KeystoreBiometricGate(
    private val prompt: BiometricPrompting,
    private val keys: GateKeys,
    private val isDeviceSecure: () -> Boolean,
    private val isEnrolled: () -> Boolean,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BiometricGate {
  override fun canOffer(): Boolean = isEnrolled()

  override fun hasScreenLock(): Boolean = isDeviceSecure()

  // The exceptions are dropped on purpose: there is no log, and each means "not proven".
  override suspend fun ask(orScreenLock: Boolean): GateAnswer =
      try {
        if (isDeviceSecure()) prove(orScreenLock) else GateAnswer.NO_SCREEN_LOCK
      } catch (cancelled: CancellationException) {
        // It is an IllegalStateException too, and has to go on.
        throw cancelled
      } catch (_: GeneralSecurityException) {
        GateAnswer.NOT_PROVEN
      } catch (_: ProviderException) {
        GateAnswer.NOT_PROVEN
      } catch (_: IllegalStateException) {
        // Among them, a key that the prompt did not unlock.
        GateAnswer.NOT_PROVEN
      } catch (_: IllegalArgumentException) {
        GateAnswer.NOT_PROVEN
      } catch (_: SecurityException) {
        GateAnswer.NOT_PROVEN
      }

  override suspend fun delete() = withContext(dispatcher) { keys.delete() }

  override fun toString() = "KeystoreBiometricGate"

  private suspend fun prove(orScreenLock: Boolean): GateAnswer {
    val mac = withContext(dispatcher) { readyMac() }
    val unlocked = prompt.ask(mac, orScreenLock) ?: return GateAnswer.NOT_PROVEN
    withContext(dispatcher) { unlocked.doFinal(PROOF) }
    return GateAnswer.PROVEN
  }

  private fun readyMac(): Mac {
    val kept = keys.get() ?: return macWith(keys.create())
    return try {
      macWith(kept)
    } catch (_: KeyPermanentlyInvalidatedException) {
      macWith(keys.create())
    }
  }

  private fun macWith(key: SecretKey): Mac = Mac.getInstance("HmacSHA256").apply { init(key) }
}

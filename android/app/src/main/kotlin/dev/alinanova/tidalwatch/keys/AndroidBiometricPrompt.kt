package dev.alinanova.tidalwatch.keys

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import dev.alinanova.tidalwatch.R
import javax.crypto.Mac
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** The gate as the app uses it, from the phone's own services. */
internal fun androidBiometricGate(context: Context): KeystoreBiometricGate {
  val app = context.applicationContext
  return KeystoreBiometricGate(
      prompt = AndroidBiometricPrompt(app),
      keys = KeystoreGateKeys(),
      isDeviceSecure = { app.getSystemService(KeyguardManager::class.java).isDeviceSecure },
      isEnrolled = {
        val manager = app.getSystemService(BiometricManager::class.java)
        manager.canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
      },
  )
}

/**
 * Android's own prompt. Kept thin, as unit tests cannot run it. It must be asked on the main
 * thread.
 */
internal class AndroidBiometricPrompt(private val context: Context) : BiometricPrompting {
  override suspend fun ask(mac: Mac, orScreenLock: Boolean): Mac? =
      suspendCancellableCoroutine { asking ->
        // The system can call back after the answer is in, or after the asker has gone.
        fun answer(unlocked: Mac?) {
          if (asking.isActive) asking.resume(unlocked)
        }
        val executor = context.mainExecutor
        val builder = BiometricPrompt.Builder(context).setTitle(context.getText(R.string.app_name))
        // With the screen lock as a way in, the prompt may have no button of its own.
        if (orScreenLock) {
          builder.setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
        } else {
          builder.setAllowedAuthenticators(BIOMETRIC_STRONG).setNegativeButton(
              context.getText(R.string.button_cancel),
              executor,
          ) { _, _ ->
            answer(null)
          }
        }
        val callback =
            object : BiometricPrompt.AuthenticationCallback() {
              override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) =
                  answer(result.cryptoObject?.mac)

              override fun onAuthenticationError(errorCode: Int, errString: CharSequence) =
                  answer(null)
            }
        val cancellation = CancellationSignal()
        asking.invokeOnCancellation { cancellation.cancel() }
        builder
            .build()
            .authenticate(BiometricPrompt.CryptoObject(mac), cancellation, executor, callback)
      }
}

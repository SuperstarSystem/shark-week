package dev.alinanova.tidalwatch.keys

import javax.crypto.Mac

/** The system's prompt for fingerprint or face. An interface so that unit tests can answer it. */
internal fun interface BiometricPrompting {
  /**
   * Shows the prompt to unlock [mac]. Returns the unlocked Mac, or null when the prompt failed or
   * was dismissed. With [orScreenLock], the phone's screen lock will do as well.
   */
  suspend fun ask(mac: Mac, orScreenLock: Boolean): Mac?
}
